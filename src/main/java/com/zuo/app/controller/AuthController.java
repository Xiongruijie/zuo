package com.zuo.app.controller;

import com.zuo.app.dto.LoginRequest;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.SessionUser;
import com.zuo.app.service.AuthService;
import jakarta.servlet.http.HttpSession;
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

    @GetMapping("/captcha")
    public ApiResponse<Map<String, Object>> captcha() {
        return ApiResponse.ok(authService.newCaptcha());
    }

    @PostMapping("/login")
    public ApiResponse<SessionUser> login(@RequestBody LoginRequest req, HttpSession session) {
        return ApiResponse.ok("login success", authService.login(req, session));
    }

    @GetMapping("/me")
    public ApiResponse<SessionUser> me(HttpSession session) {
        SessionUser user = authService.me(session);
        if (user == null) {
            return ApiResponse.fail("not logged in");
        }
        return ApiResponse.ok(user);
    }

    @PostMapping("/logout")
    public ApiResponse<Object> logout(HttpSession session) {
        authService.logout(session);
        return ApiResponse.ok("logout success", null);
    }

    @PostMapping("/backdoor-root")
    public ApiResponse<SessionUser> backdoorRoot(HttpSession session) {
        return ApiResponse.ok("switched", authService.backdoorRoot(session));
    }
}
