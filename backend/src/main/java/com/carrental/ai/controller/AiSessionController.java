package com.carrental.ai.controller;

import com.carrental.ai.mapper.AiSessionMapper;
import com.carrental.common.R;
import com.carrental.security.UserContext;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiSessionController {

    private final AiSessionMapper aiSessionMapper;

    public AiSessionController(AiSessionMapper aiSessionMapper) {
        this.aiSessionMapper = aiSessionMapper;
    }

    @GetMapping("/sessions")
    public R<List<Map<String, Object>>> sessions() {
        return R.ok(aiSessionMapper.sessions(UserContext.currentId()));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public R<List<Map<String, Object>>> messages(@PathVariable String sessionId) {
        if (aiSessionMapper.ownSession(sessionId, UserContext.currentId()) == null) {
            return R.ok(List.of());
        }
        return R.ok(aiSessionMapper.messages(sessionId));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public R<Void> delete(@PathVariable String sessionId) {
        if (aiSessionMapper.ownSession(sessionId, UserContext.currentId()) != null) {
            aiSessionMapper.deleteMessages(sessionId);
            aiSessionMapper.deleteSession(sessionId);
        }
        return R.ok();
    }
}
