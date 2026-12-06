package com.carrental.user.service;

import com.carrental.common.BizException;
import com.carrental.security.JwtService;
import com.carrental.user.entity.User;
import com.carrental.user.mapper.UserMapper;
import com.carrental.wallet.mapper.WalletMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final WalletMapper walletMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthService(UserMapper userMapper, WalletMapper walletMapper,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginRateLimiter loginRateLimiter) {
        this.userMapper = userMapper;
        this.walletMapper = walletMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
    }

    @Transactional
    public Map<String, Object> register(String username, String rawPassword, String nickname, String phone) {
        if (userMapper.findByUsername(username) != null) {
            throw new BizException("用户名已存在");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname(nickname == null || nickname.isBlank() ? username : nickname);
        user.setPhone(phone);
        user.setRole("CUSTOMER");
        user.setStatus(1);
        user.setAuthStatus(0);
        user.setCreateTime(LocalDateTime.now());
        userMapper.insert(user);

        walletMapper.initIfAbsent(user.getId());
        return tokenPayload(user);
    }

    public Map<String, Object> login(String username, String rawPassword, String clientIp) {
        loginRateLimiter.assertNotLocked(username, clientIp);
        User user = userMapper.findByUsername(username);
        if (user == null || !passwordEncoder.matches(rawPassword, user.getPassword())) {
            loginRateLimiter.recordFailure(username, clientIp);
            throw new BizException("用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException("账号已被禁用");
        }
        loginRateLimiter.reset(username, clientIp);
        return tokenPayload(user);
    }

    public Map<String, Object> me(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        data.put("phone", user.getPhone());
        data.put("avatar", user.getAvatar());
        data.put("role", user.getRole());
        data.put("authStatus", user.getAuthStatus());
        return data;
    }

    private Map<String, Object> tokenPayload(User user) {
        String token = jwtService.issue(user.getId(), user.getUsername(), user.getRole(),
                user.getTokenVersion());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        data.put("role", user.getRole());
        return data;
    }
}
