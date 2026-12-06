package com.carrental.ai.controller;

import com.carrental.ai.mapper.AiSessionMapper;
import com.carrental.ai.service.AiRateLimiter;
import com.carrental.common.BizException;
import com.carrental.common.ErrorCode;
import com.carrental.security.InternalJwtService;
import com.carrental.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.netty.http.client.HttpClient;
import reactor.core.Disposable;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * AI 对话入口（BFF）。
 * 浏览器 → Java（校验用户 JWT）→ 签内部 JWT → Python → SSE 逐块回传。
 * 约束：每个 chunk 立即 send，不攒批；首 token 超时 20s（responseTimeout）。
 */
@RestController
@RequestMapping("/api/ai")
public class AiProxyController {

    private static final Logger log = LoggerFactory.getLogger(AiProxyController.class);
    private static final long SSE_TIMEOUT_MS = 300_000L;

    private final WebClient webClient;
    private final InternalJwtService internalJwtService;
    private final AiSessionMapper aiSessionMapper;
    private final ObjectMapper objectMapper;
    private final AiRateLimiter rateLimiter;

    public AiProxyController(WebClient.Builder builder,
                             @Value("${app.ai.base-url}") String aiBaseUrl,
                             InternalJwtService internalJwtService,
                             AiSessionMapper aiSessionMapper,
                             ObjectMapper objectMapper,
                             AiRateLimiter rateLimiter) {
        HttpClient httpClient = HttpClient.create()
                .responseTimeout(Duration.ofSeconds(20))
                .option(io.netty.channel.ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000);
        this.webClient = builder
                .baseUrl(aiBaseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
        this.internalJwtService = internalJwtService;
        this.aiSessionMapper = aiSessionMapper;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
    }

    public record ChatReq(String sessionId, String message, String cityCode, Map<String, Object> context) {
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody ChatReq req) {
        Long userId = UserContext.currentId();
        validate(req);
        rateLimiter.check(userId);
        String traceId = "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String sessionId = resolveSession(req.sessionId(), userId);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);

        Map<String, Object> meta = new HashMap<>();
        meta.put("sessionId", sessionId);
        meta.put("traceId", traceId);
        meta.put("model", "deepseek-chat");
        try {
            emitter.send(SseEmitter.event().name("meta").data(meta, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            emitter.completeWithError(e);
            return emitter;
        }

        String internalToken = internalJwtService.issue(userId, traceId);
        Map<String, Object> payload = new HashMap<>();
        payload.put("session_id", sessionId);
        payload.put("message", req.message());
        payload.put("city_code", req.cityCode());
        payload.put("context", req.context() == null ? Map.of() : req.context());

        // 会话与用户消息先落库，助手消息在流结束时补写
        String title = req.message() == null ? "新会话" : req.message().trim();
        if (title.length() > 30) {
            title = title.substring(0, 30);
        }
        aiSessionMapper.ensureSession(sessionId, userId, title);
        aiSessionMapper.insertMessage(sessionId, "user", req.message(), null, 0, 0);

        StringBuilder assistant = new StringBuilder();
        AtomicBoolean saved = new AtomicBoolean(false);
        AtomicReference<Disposable> subscriptionRef = new AtomicReference<>();
        long startedAt = System.currentTimeMillis();

        Runnable persistAssistant = () -> {
            if (!saved.compareAndSet(false, true)) {
                return;
            }
            String content = assistant.toString();
            try {
                if (!content.isBlank()) {
                    aiSessionMapper.insertMessage(sessionId, "assistant", content, null, 0,
                            (int) (System.currentTimeMillis() - startedAt));
                }
                aiSessionMapper.addMessageCount(sessionId, content.isBlank() ? 1 : 2);
            } catch (Exception e) {
                log.warn("AI 会话落库失败 session={}: {}", sessionId, e.toString());
            }
        };

        Flux<ServerSentEvent<String>> upstream = webClient.post()
                .uri("/v1/chat/stream")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(payload)
                .retrieve()
                .bodyToFlux(new ParameterizedTypeReference<ServerSentEvent<String>>() {
                });

        Disposable subscription = upstream.subscribe(
                ev -> {
                    try {
                        String name = (ev.event() == null || ev.event().isBlank()) ? "message" : ev.event();
                        // meta 由 Java 生成并已下发，上游的 meta 直接丢弃，避免前端收到两个 meta
                        if ("meta".equals(name)) {
                            return;
                        }
                        String data = ev.data() == null ? "" : ev.data();
                        if ("message".equals(name)) {
                            try {
                                JsonNode node = objectMapper.readTree(data);
                                assistant.append(node.path("delta").asText(""));
                            } catch (Exception ignored) {
                                // 非 JSON 消息不参与持久化
                            }
                        }
                        emitter.send(SseEmitter.event().name(name).data(data, MediaType.TEXT_PLAIN));
                    } catch (Exception e) {
                        emitter.completeWithError(e);
                    }
                },
                err -> {
                    log.warn("AI 服务调用失败 traceId={}: {}", traceId, err.toString());
                    persistAssistant.run();
                    try {
                        emitter.send(SseEmitter.event().name("error").data(
                                "{\"code\":\"AI_UNAVAILABLE\",\"msg\":\"智能助手暂时不可用，请稍后再试\"}",
                                MediaType.TEXT_PLAIN));
                    } catch (Exception ignored) {
                        // 客户端可能已断开
                    }
                    emitter.complete();
                },
                () -> {
                    persistAssistant.run();
                    emitter.complete();
                });
        subscriptionRef.set(subscription);

        emitter.onTimeout(() -> {
            subscriptionRef.get().dispose();
            persistAssistant.run();
            emitter.complete();
        });
        emitter.onError(t -> {
            subscriptionRef.get().dispose();
            persistAssistant.run();
        });
        emitter.onCompletion(persistAssistant);
        return emitter;
    }

    /** 输入边界：超长消息直接拒绝，避免把成本放大到模型侧 */
    private void validate(ChatReq req) {
        if (req == null || req.message() == null || req.message().isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请输入要咨询的问题");
        }
        if (req.message().length() > 2000) {
            throw new BizException(ErrorCode.BAD_REQUEST, "消息长度不能超过 2000 字");
        }
        if (req.sessionId() != null && req.sessionId().length() > 64) {
            throw new BizException(ErrorCode.BAD_REQUEST, "会话标识过长");
        }
    }

    /**
     * 会话归属校验：客户端传入的 sessionId 必须已属于当前用户，否则拒绝。
     * 不做这一步的话，ensureSession 的 INSERT IGNORE 会被别人的会话"吞掉"，
     * 攻击者的消息会写进受害者会话，模型也会加载受害者的对话记忆（越权，R-02）。
     * 为空时由服务端生成，格式 s_{userId}_{millis}。
     */
    private String resolveSession(String clientSessionId, Long userId) {
        if (clientSessionId == null || clientSessionId.isBlank()) {
            return "s_" + userId + "_" + System.currentTimeMillis();
        }
        String sessionId = clientSessionId.trim();
        if (!sessionId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "会话标识格式不正确");
        }
        if (aiSessionMapper.ownSession(sessionId, userId) == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "会话不存在或无权访问");
        }
        return sessionId;
    }
}
