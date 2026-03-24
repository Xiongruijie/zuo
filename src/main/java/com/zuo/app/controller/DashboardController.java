package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.FeedbackRecord;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.model.WarningItem;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import com.zuo.app.service.ScoreService;
import com.zuo.app.service.WarningService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final AccessService access;
    private final InMemoryStore store;
    private final WarningService warningService;
    private final ScoreService scoreService;

    public DashboardController(AccessService access, InMemoryStore store, WarningService warningService, ScoreService scoreService) {
        this.access = access;
        this.store = store;
        this.warningService = warningService;
        this.scoreService = scoreService;
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(HttpSession session) {
        SessionUser login = access.requireLogin(session);

        List<EventRecord> events = store.listEvents().stream().filter(event -> canViewEvent(login, event)).toList();
        List<WarningItem> warnings = warningService.calculateWarnings(login);
        List<FeedbackRecord> feedbacks = store.listFeedbacks().stream()
                .filter(item -> login.role == Role.ROOT_ADMIN || login.branch.equals(item.branch))
                .toList();

        Map<String, Object> data = new HashMap<>();
        data.put("eventCount", events.size());
        data.put("warningCount", warnings.size());
        data.put("pendingWarningCount", warnings.stream().filter(item -> "pending".equals(item.status)).count());
        data.put("feedbackCount", feedbacks.size());
        data.put("pendingFeedbackCount", feedbacks.stream().filter(item -> "pending".equals(item.status)).count());
        return ApiResponse.ok(data);
    }

    @GetMapping("/leaderboard")
    public ApiResponse<List<Map<String, Object>>> leaderboard(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        Map<Long, Double> scoreMap = scoreService.buildCurrentMonthScoreMap();
        List<String> visibleDepts = collectVisibleDepts(login);
        List<Map<String, Object>> result = new ArrayList<>();

        for (String dept : visibleDepts) {
            List<UserAccount> users = store.listUsers().stream()
                    .filter(user -> user.role != Role.ROOT_ADMIN)
                    .filter(user -> dept.equals(user.dept))
                    .sorted((left, right) -> {
                        double rightScore = scoreMap.getOrDefault(right.id, 100.0);
                        double leftScore = scoreMap.getOrDefault(left.id, 100.0);
                        int byScore = Double.compare(rightScore, leftScore);
                        if (byScore != 0) {
                            return byScore;
                        }
                        return Long.compare(left.id, right.id);
                    })
                    .toList();

            List<Map<String, Object>> rows = new ArrayList<>();
            for (int i = 0; i < users.size(); i++) {
                UserAccount user = users.get(i);
                Map<String, Object> row = new HashMap<>();
                row.put("rank", i + 1);
                row.put("userId", user.id);
                row.put("name", user.name);
                row.put("role", user.role);
                row.put("roleLabel", user.role.getLabel());
                row.put("dept", user.dept);
                row.put("monthScore", scoreMap.getOrDefault(user.id, 100.0));
                rows.add(row);
            }

            Map<String, Object> group = new HashMap<>();
            group.put("dept", dept);
            group.put("rows", rows);
            result.add(group);
        }

        return ApiResponse.ok(result);
    }

    private List<String> collectVisibleDepts(SessionUser login) {
        if (login.role == Role.ROOT_ADMIN) {
            return store.listUsers().stream()
                    .filter(user -> user.role != Role.ROOT_ADMIN)
                    .map(user -> user.dept)
                    .filter(dept -> dept != null && !dept.isBlank())
                    .distinct()
                    .sorted()
                    .toList();
        }
        return login.dept == null || login.dept.isBlank() ? List.of() : List.of(login.dept);
    }

    private boolean canViewEvent(SessionUser login, EventRecord event) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN) {
            return login.dept.equals(event.dept);
        }
        if (login.role == Role.DEPT_LEADER) {
            return login.dept.equals(event.dept);
        }
        return login.id.equals(event.ownerUserId);
    }
}
