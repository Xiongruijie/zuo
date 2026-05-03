package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    public ApiResponse<List<Map<String, Object>>> leaderboard(
            HttpSession session,
            @RequestParam(name = "dept", required = false) List<String> selectedDepts
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        Map<Long, Double> scoreMap = scoreService.buildCurrentYearScoreMap();
        List<Map<String, Object>> result = new ArrayList<>();
        List<UserAccount> nonRootUsers = store.listUsers().stream()
                .filter(user -> user.role != Role.ROOT_ADMIN)
                .filter(user -> !access.isManagerSubject(user))
                .toList();

        if (login.role == Role.ROOT_ADMIN) {
            List<String> visibleDepts = nonRootUsers.stream()
                    .map(user -> user.dept)
                    .filter(dept -> dept != null && !dept.isBlank())
                    .distinct()
                    .sorted()
                    .toList();

            List<String> depts = normalizeSelectedDepts(selectedDepts, visibleDepts);
            if (depts.isEmpty()) {
                Map<String, Object> group = new HashMap<>();
                group.put("dept", "\u5168\u90E8\u95E8");
                group.put("rows", buildRows(sortUsersByScore(nonRootUsers, scoreMap), scoreMap));
                result.add(group);
                return ApiResponse.ok(result);
            }

            for (String dept : depts) {
                List<UserAccount> users = nonRootUsers.stream()
                        .filter(user -> access.canViewUser(login, user))
                        .filter(user -> dept.equals(user.dept))
                        .toList();

                Map<String, Object> group = new HashMap<>();
                group.put("dept", dept);
                group.put("rows", buildRows(sortUsersByScore(users, scoreMap), scoreMap));
                result.add(group);
            }
            return ApiResponse.ok(result);
        }

        List<String> visibleDepts = collectVisibleDepts(login);
        for (String dept : visibleDepts) {
            List<UserAccount> users = nonRootUsers.stream()
                    .filter(user -> access.canViewUser(login, user))
                    .filter(user -> dept.equals(user.dept))
                    .toList();

            Map<String, Object> group = new HashMap<>();
            group.put("dept", dept);
            group.put("rows", buildRows(sortUsersByScore(users, scoreMap), scoreMap));
            result.add(group);
        }

        return ApiResponse.ok(result);
    }

    private List<String> normalizeSelectedDepts(List<String> selectedDepts, List<String> visibleDepts) {
        if (selectedDepts == null || selectedDepts.isEmpty()) {
            return List.of();
        }
        Set<String> deduplicated = new LinkedHashSet<>();
        for (String dept : selectedDepts) {
            if (dept == null) {
                continue;
            }
            String value = dept.trim();
            if (value.isEmpty()) {
                continue;
            }
            deduplicated.add(value);
        }
        if (deduplicated.size() > 2) {
            throw new AppException(400, "At most two departments can be selected");
        }

        Set<String> visibleSet = Set.copyOf(visibleDepts);
        for (String dept : deduplicated) {
            if (!visibleSet.contains(dept)) {
                throw new AppException(400, "Invalid department filter: " + dept);
            }
        }
        return List.copyOf(deduplicated);
    }

    private List<UserAccount> sortUsersByScore(List<UserAccount> users, Map<Long, Double> scoreMap) {
        return users.stream()
                .sorted(Comparator
                        .comparingDouble((UserAccount user) -> scoreMap.getOrDefault(user.id, 100.0))
                        .reversed()
                        .thenComparingLong(user -> user.id == null ? Long.MAX_VALUE : user.id))
                .toList();
    }

    private List<Map<String, Object>> buildRows(List<UserAccount> users, Map<Long, Double> scoreMap) {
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
            double score = scoreMap.getOrDefault(user.id, 100.0);
            row.put("yearScore", score);
            row.put("monthScore", score);
            rows.add(row);
        }
        return rows;
    }

    private List<String> collectVisibleDepts(SessionUser login) {
        return store.listUsers().stream()
                .filter(user -> user.role != Role.ROOT_ADMIN)
                .filter(user -> !access.isManagerSubject(user))
                .filter(user -> access.canViewUser(login, user))
                .map(user -> user.dept)
                .filter(dept -> dept != null && !dept.isBlank())
                .distinct()
                .sorted()
                .toList();
    }

    private boolean canViewEvent(SessionUser login, EventRecord event) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.id != null && login.id.equals(event.ownerUserId)) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN || login.role == Role.DEPT_LEADER) {
            if (event == null || event.ownerUserId == null) {
                return false;
            }
            UserAccount owner = store.findUserById(event.ownerUserId);
            if (owner == null) {
                return false;
            }
            return access.canManageUser(login, owner);
        }
        return false;
    }
}
