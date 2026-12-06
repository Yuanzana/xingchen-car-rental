package com.carrental.user.controller;

import com.carrental.common.R;
import com.carrental.security.UserContext;
import com.carrental.user.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public record LoginReq(@NotBlank String username, @NotBlank String password) {
    }

    public record RegisterReq(@NotBlank @Size(min = 4, max = 20) String username,
                              @NotBlank @Size(min = 6, max = 32) String password,
                              String nickname,
                              String phone) {
    }

    @PostMapping("/login")
    public R<Map<String, Object>> login(@Valid @RequestBody LoginReq req, HttpServletRequest request) {
        return R.ok(authService.login(req.username(), req.password(), request.getRemoteAddr()));
    }

    @PostMapping("/register")
    public R<Map<String, Object>> register(@Valid @RequestBody RegisterReq req) {
        return R.ok(authService.register(req.username(), req.password(), req.nickname(), req.phone()));
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(authService.me(UserContext.currentId()));
    }
}
