package com.zuo.app.platform.controller;

import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.service.AuthService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PlatformPageController {

    private final AuthService authService;

    public PlatformPageController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/index.html";
    }

    @GetMapping("/platform/login")
    public String login(HttpSession session) {
        if (currentUser(session) != null) {
            return "redirect:/platform/console";
        }
        return "platform/login";
    }

    @GetMapping("/platform")
    public String platformRoot(HttpSession session) {
        if (currentUser(session) == null) {
            return "redirect:/platform/login";
        }
        return "redirect:/platform/console";
    }

    @GetMapping("/platform/console")
    public String console(HttpSession session, Model model) {
        SessionUser user = currentUser(session);
        if (user == null) {
            return "redirect:/platform/login";
        }
        model.addAttribute("userName", user.name);
        model.addAttribute("userRole", user.role.name());
        model.addAttribute("userRoleLabel", roleLabel(user.role));
        return "platform/console";
    }

    @GetMapping("/platform/module/access-center")
    public String accessCenter(HttpSession session, Model model) {
        SessionUser user = currentUser(session);
        if (user == null) {
            return "redirect:/platform/login";
        }
        if (user.role != Role.ROOT_ADMIN) {
            return "redirect:/platform/console?forbidden=access-center";
        }
        model.addAttribute("userName", user.name);
        model.addAttribute("userRole", user.role.name());
        model.addAttribute("userRoleLabel", roleLabel(user.role));
        return "platform/access-center";
    }

    @GetMapping("/platform/module/style-quant")
    public String styleQuant(HttpSession session) {
        if (currentUser(session) == null) {
            return "redirect:/platform/login";
        }
        return "redirect:/style-quant.html";
    }

    @GetMapping("/platform/module/party-meeting")
    public String partyMeetingPlaceholder(HttpSession session) {
        if (currentUser(session) == null) {
            return "redirect:/platform/login";
        }
        return "platform/party-meeting";
    }

    private SessionUser currentUser(HttpSession session) {
        return authService.me(session);
    }
    private String roleLabel(Role role) {
        if (role == null) {
            return "未登录";
        }
        return switch (role) {
            case ROOT_ADMIN -> "党总支管理员";
            case BRANCH_ADMIN -> "科室管理员";
            case DEPT_LEADER -> "科室领导";
            case STAFF -> "普通职员";
        };
    }
}

