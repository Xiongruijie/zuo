package com.zuo.app.controller;

import com.zuo.app.dto.WarningStatusRequest;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.WarningConfig;
import com.zuo.app.model.WarningItem;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.WarningService;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/warnings")
public class WarningController {

    private final AccessService access;
    private final WarningService warningService;

    public WarningController(AccessService access, WarningService warningService) {
        this.access = access;
        this.warningService = warningService;
    }

    @GetMapping
    public ApiResponse<List<WarningItem>> list(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        return ApiResponse.ok(warningService.calculateWarnings(login));
    }

    @GetMapping("/config")
    public ApiResponse<WarningConfig> config(HttpSession session) {
        access.requireLogin(session);
        return ApiResponse.ok(warningService.getConfig());
    }

    @PutMapping("/config")
    public ApiResponse<WarningConfig> updateConfig(@RequestBody WarningConfig req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN);
        return ApiResponse.ok("\u9608\u503c\u66f4\u65b0\u6210\u529f", warningService.updateConfig(req));
    }

    @PutMapping("/status")
    public ApiResponse<Object> updateStatus(@RequestBody WarningStatusRequest req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);
        if (!StringUtils.hasText(req.key) || !StringUtils.hasText(req.status)) {
            throw new AppException(400, "\u8bf7\u6c42\u53c2\u6570\u4e0d\u5b8c\u6574");
        }
        warningService.updateStatus(req.key, req.status);
        return ApiResponse.ok("\u66f4\u65b0\u6210\u529f", null);
    }
}
