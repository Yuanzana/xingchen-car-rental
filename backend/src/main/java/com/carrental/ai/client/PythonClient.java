package com.carrental.ai.client;

import com.carrental.common.BizException;
import com.carrental.security.InternalJwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/** Java → Python 的内部调用客户端（知识库重建、召回测试、AI 文案）。 */
@Component
public class PythonClient {

    /**
     * 全量重建要跑 embedding，几十篇文档很容易超过 20s；
     * 之前用 20s 超时会在 Python 其实已经成功的情况下把文档标成"失败"（R-07）。
     * 重建走长超时的 client，其余调用保持短超时。
     */
    private static final Duration REBUILD_TIMEOUT = Duration.ofSeconds(180);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    private final WebClient webClient;
    private final WebClient longWebClient;
    private final InternalJwtService internalJwtService;

    public PythonClient(WebClient.Builder builder,
                        @Value("${app.ai.base-url}") String baseUrl,
                        InternalJwtService internalJwtService) {
        this.webClient = builder.baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(createHttpClient(DEFAULT_TIMEOUT)))
                .build();
        this.longWebClient = builder.baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(createHttpClient(REBUILD_TIMEOUT)))
                .build();
        this.internalJwtService = internalJwtService;
    }

    private static HttpClient createHttpClient(Duration responseTimeout) {
        return HttpClient.create()
                .responseTimeout(responseTimeout)
                .option(io.netty.channel.ChannelOption.CONNECT_TIMEOUT_MILLIS, 2000);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> post(WebClient client, Duration blockTimeout, String path,
                                     Map<String, Object> body, Long userId) {
        try {
            return client.post().uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(userId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(blockTimeout);
        } catch (Exception e) {
            throw new BizException("AI 服务暂不可用：" + rootMessage(e));
        }
    }

    private Map<String, Object> post(String path, Map<String, Object> body, Long userId) {
        return post(webClient, Duration.ofSeconds(20), path, body, userId);
    }

    private Map<String, Object> delete(String path, Long userId) {
        try {
            return webClient.delete().uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(userId))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(Duration.ofSeconds(10));
        } catch (Exception e) {
            throw new BizException("AI 服务暂不可用：" + rootMessage(e));
        }
    }

    /** 全量重建：Python 侧按文档拉全量分块并逐批向量化，允许最长 180s */
    public Map<String, Object> rebuild(Long userId) {
        return post(longWebClient, REBUILD_TIMEOUT, "/v1/kb/rebuild", Map.of(), userId);
    }

    public Map<String, Object> deleteDoc(Long userId, Long docId) {
        return delete("/v1/kb/" + docId, userId);
    }

    public Map<String, Object> searchTest(Long userId, String question, int topK) {
        return post("/v1/kb/search-test", Map.of("question", question, "top_k", topK), userId);
    }

    public String copywriting(Long userId, Map<String, Object> car) {
        Map<String, Object> data = post("/v1/copywriting/car", car, userId);
        Object text = data == null ? null : data.get("text");
        return text == null ? "" : String.valueOf(text);
    }

    private String token(Long userId) {
        return internalJwtService.issue(userId == null ? 0L : userId,
                "kb_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
    }

    private String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        return msg == null ? "连接失败" : msg.length() > 120 ? msg.substring(0, 120) : msg;
    }
}
