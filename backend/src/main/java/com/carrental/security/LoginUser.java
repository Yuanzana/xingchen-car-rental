package com.carrental.security;

/** 登录用户（放入 SecurityContext 的 principal） */
public record LoginUser(Long id, String username, String role, Integer tokenVersion) {
}
