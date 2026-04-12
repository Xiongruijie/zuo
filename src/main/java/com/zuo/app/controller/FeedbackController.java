package com.zuo.app.controller;

import com.zuo.app.dto.StatusRequest;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.FeedbackRecord;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    private final InMemoryStore store;
    private final AccessService access;

    public FeedbackController(InMemoryStore store, AccessService access) {
        this.store = store;
        this.access = access;
    }

    @PostMapping("/public")
    public ApiResponse<FeedbackRecord> submitPublic(@RequestBody FeedbackRecord req) {
        if (req == null || !StringUtils.hasText(req.content)) {
            throw new AppException(400, "feedback content is required");
        }
        FeedbackRecord item = new FeedbackRecord();
        item.anonymous = req.anonymous;
        item.content = req.content;
        item.branch = StringUtils.hasText(req.branch) ? req.branch : "unspecified";
        item.reporterName = req.anonymous ? "anonymous" : req.reporterName;
        item.reporterContact = req.anonymous ? "" : req.reporterContact;
        item.status = "pending";
        item.createdAt = LocalDateTime.now();
        store.saveFeedback(item);
        return ApiResponse.ok("submitted", item);
    }

    @GetMapping
    public ApiResponse<List<FeedbackRecord>> list(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        List<FeedbackRecord> list = store.listFeedbacks().stream()
                .filter(f -> login.role == Role.ROOT_ADMIN || login.branch.equals(f.branch))
                .toList();
        return ApiResponse.ok(list);
    }

    @PutMapping("/{id}/status")
    public ApiResponse<FeedbackRecord> updateStatus(@PathVariable Long id, @RequestBody StatusRequest req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        FeedbackRecord item = store.findFeedbackById(id);
        if (item == null) {
            throw new AppException(404, "feedback not found");
        }
        if (login.role != Role.ROOT_ADMIN && !login.branch.equals(item.branch)) {
            throw new AppException(403, "can only handle feedback in current branch");
        }

        item.status = StringUtils.hasText(req.status) ? req.status : item.status;
        store.saveFeedback(item);
        return ApiResponse.ok("updated", item);
    }
}