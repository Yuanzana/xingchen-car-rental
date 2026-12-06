package com.carrental.security;

import com.carrental.common.BizException;
import com.carrental.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class UserContext {

    private UserContext() {
    }

    public static LoginUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser user)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return user;
    }

    public static Long currentId() {
        return current().id();
    }

    /** 公开接口的可选登录态：未登录返回 null，不抛异常 */
    public static Long currentIdOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser user) {
            return user.id();
        }
        return null;
    }

    /** 内部服务身份（AI 服务回调时由 InternalAuthFilter 写入） */
    public static InternalPrincipal internal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof InternalPrincipal p)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "内部调用未授权");
        }
        return p;
    }

    public record InternalPrincipal(Long userId, String traceId) {
    }
}
