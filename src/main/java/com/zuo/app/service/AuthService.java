package com.zuo.app.service;

import com.zuo.app.dto.LoginRequest;
import com.zuo.app.model.AppException;
import com.zuo.app.model.CaptchaItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class AuthService {

    private final InMemoryStore store;

    public AuthService(InMemoryStore store) {
        this.store = store;
    }

    public Map<String, Object> newCaptcha() {
        int a = ThreadLocalRandom.current().nextInt(1, 10);
        int b = ThreadLocalRandom.current().nextInt(1, 10);
        CaptchaItem item = new CaptchaItem();
        item.id = UUID.randomUUID().toString().replace("-", "");
        item.code = String.valueOf(a + b);
        item.challenge = a + " + " + b + " = ?";
        item.expireAt = LocalDateTime.now().plusMinutes(5);
        store.putCaptcha(item);

        Map<String, Object> res = new HashMap<>();
        res.put("captchaId", item.id);
        res.put("challenge", item.challenge);
        return res;
    }

    public SessionUser login(LoginRequest req, HttpSession session) {
        if (req == null || !StringUtils.hasText(req.username) || !StringUtils.hasText(req.password)
                || !StringUtils.hasText(req.captchaId) || !StringUtils.hasText(req.captchaCode)) {
            throw new AppException(400, "invalid login payload");
        }

        CaptchaItem captcha = store.findCaptcha(req.captchaId);
        if (captcha == null || !captcha.code.equals(req.captchaCode.trim())) {
            throw new AppException(400, "captcha invalid or expired");
        }

        UserAccount user = store.findUserByUsername(req.username);
        if (user == null || !user.password.equals(req.password)) {
            throw new AppException(401, "username or password invalid");
        }
        if (!user.enabled) {
            throw new AppException(403, "account disabled");
        }

        SessionUser loginUser = user.toSessionUser();
        session.setAttribute(AccessService.SESSION_KEY, loginUser);
        store.removeCaptcha(req.captchaId);
        return loginUser;
    }

    public SessionUser me(HttpSession session) {
        Object raw = session.getAttribute(AccessService.SESSION_KEY);
        if (raw instanceof SessionUser user) {
            return user;
        }
        return null;
    }

    public SessionUser backdoorRoot(HttpSession session) {
        SessionUser current = me(session);
        if (current == null) {
            throw new AppException(401, "please login first");
        }
        UserAccount root = store.findUserByUsername("root");
        SessionUser switched;
        if (root != null && root.enabled) {
            switched = root.toSessionUser();
        } else {
            switched = new SessionUser(current.id, current.username, current.name, Role.ROOT_ADMIN, current.branch, current.dept);
        }
        session.setAttribute(AccessService.SESSION_KEY, switched);
        return switched;
    }

    public void logout(HttpSession session) {
        session.invalidate();
    }
}
