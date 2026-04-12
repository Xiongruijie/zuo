package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.EventRuleItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private static final int MAX_HEATMAP_CATEGORY_SIZE = 12;
    private static final int MAX_TREND_CATEGORY_SIZE = 8;
    private static final String UNCATEGORIZED = "未分类";
    private static final String EVENT_NATURE_POSITIVE = "POSITIVE";
    private static final String EVENT_NATURE_ALERT = "ALERT";

    private final AccessService access;
    private final InMemoryStore store;

    public AnalyticsController(AccessService access, InMemoryStore store) {
        this.access = access;
        this.store = store;
    }

    @GetMapping("/department-trend")
    public ApiResponse<List<Map<String, Object>>> departmentTrend(
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();

        Map<LocalDate, Double> dayScore = new LinkedHashMap<>();
        LocalDate day = startDate;
        while (!day.isAfter(endDate)) {
            dayScore.put(day, 0.0);
            day = day.plusDays(1);
        }

        for (EventRecord e : store.listEvents()) {
            if (!canViewEvent(login, e)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(e.dept)) {
                continue;
            }
            if (!matchesCategory(e, category)) {
                continue;
            }
            if (e.occurredAt.isBefore(startDate) || e.occurredAt.isAfter(endDate)) {
                continue;
            }
            dayScore.put(e.occurredAt, dayScore.getOrDefault(e.occurredAt, 0.0) + e.scoreDelta);
        }

        List<Map<String, Object>> points = new ArrayList<>();
        double cumulative = 100;
        for (Map.Entry<LocalDate, Double> entry : dayScore.entrySet()) {
            cumulative += entry.getValue();
            Map<String, Object> point = new HashMap<>();
            point.put("label", entry.getKey().toString());
            point.put("value", cumulative);
            points.add(point);
        }
        return ApiResponse.ok(points);
    }

    @GetMapping("/personal-trend")
    public ApiResponse<List<Map<String, Object>>> personalTrend(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        Long targetUserId = userId;
        if (targetUserId == null || login.role == Role.STAFF) {
            targetUserId = login.id;
        }

        if (login.role == Role.DEPT_LEADER || login.role == Role.BRANCH_ADMIN) {
            UserAccount user = store.findUserById(targetUserId);
            if (user == null) {
                targetUserId = login.id;
            } else if (login.role == Role.DEPT_LEADER && !login.dept.equals(user.dept)) {
                targetUserId = login.id;
            } else if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(user.dept)) {
                targetUserId = login.id;
            }
        }

        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();

        Map<LocalDate, Double> dayScore = new LinkedHashMap<>();
        LocalDate day = startDate;
        while (!day.isAfter(endDate)) {
            dayScore.put(day, 0.0);
            day = day.plusDays(1);
        }

        for (EventRecord e : store.listEvents()) {
            if (!targetUserId.equals(e.ownerUserId)) {
                continue;
            }
            if (!matchesCategory(e, category)) {
                continue;
            }
            if (e.occurredAt.isBefore(startDate) || e.occurredAt.isAfter(endDate)) {
                continue;
            }
            dayScore.put(e.occurredAt, dayScore.getOrDefault(e.occurredAt, 0.0) + e.scoreDelta);
        }

        List<Map<String, Object>> points = new ArrayList<>();
        double cumulative = 100;
        for (Map.Entry<LocalDate, Double> entry : dayScore.entrySet()) {
            cumulative += entry.getValue();
            Map<String, Object> point = new HashMap<>();
            point.put("label", entry.getKey().toString());
            point.put("value", cumulative);
            points.add(point);
        }

        return ApiResponse.ok(points);
    }

    @GetMapping("/event-distribution")
    public ApiResponse<List<Map<String, Object>>> eventDistribution(
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long userId,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : null;
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : null;
        String targetSubject = normalizeSubject(subject);
        Map<String, Integer> counter = new HashMap<>();

        for (EventRecord e : store.listEvents()) {
            if (!canViewEvent(login, e)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(e.dept)) {
                continue;
            }
            if (!matchesCategory(e, category)) {
                continue;
            }
            if (userId != null && !userId.equals(e.ownerUserId)) {
                continue;
            }
            if (e.occurredAt == null) {
                continue;
            }
            if (startDate != null && e.occurredAt.isBefore(startDate)) {
                continue;
            }
            if (endDate != null && e.occurredAt.isAfter(endDate)) {
                continue;
            }
            if (!matchesSubject(e, targetSubject)) {
                continue;
            }
            String key = eventCategoryLabel(e);
            counter.put(key, counter.getOrDefault(key, 0) + 1);
        }

        List<Map<String, Object>> list = counter.entrySet().stream().map(e -> {
            Map<String, Object> row = new HashMap<>();
            row.put("label", e.getKey());
            row.put("value", e.getValue());
            return row;
        }).sorted(Comparator
                .comparing((Map<String, Object> row) -> ((Number) row.get("value")).intValue(), Comparator.reverseOrder())
                .thenComparing(row -> String.valueOf(row.get("label")), Comparator.naturalOrder()))
                .toList();

        return ApiResponse.ok(list);
    }

    @GetMapping("/event-heatmap")
    public ApiResponse<Map<String, Object>> eventHeatmap(
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long userId,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();
        if (startDate.isAfter(endDate)) {
            LocalDate tmp = startDate;
            startDate = endDate;
            endDate = tmp;
        }
        String targetSubject = normalizeSubject(subject);

        Map<String, Integer> categoryTotals = new HashMap<>();
        Map<String, Map<LocalDate, Integer>> categoryDayCounts = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (!canViewEvent(login, event)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(event.dept)) {
                continue;
            }
            if (userId != null && !userId.equals(event.ownerUserId)) {
                continue;
            }
            if (event.occurredAt == null || event.occurredAt.isBefore(startDate) || event.occurredAt.isAfter(endDate)) {
                continue;
            }
            if (!matchesSubject(event, targetSubject)) {
                continue;
            }
            String categoryLabel = eventCategoryLabel(event);
            categoryTotals.put(categoryLabel, categoryTotals.getOrDefault(categoryLabel, 0) + 1);
            Map<LocalDate, Integer> dayCounter = categoryDayCounts.computeIfAbsent(categoryLabel, k -> new HashMap<>());
            dayCounter.put(event.occurredAt, dayCounter.getOrDefault(event.occurredAt, 0) + 1);
        }

        List<String> xLabels = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            xLabels.add(cursor.toString());
            cursor = cursor.plusDays(1);
        }

        List<String> yLabels = categoryTotals.entrySet().stream()
                .sorted(Comparator
                        .comparing((Map.Entry<String, Integer> item) -> item.getValue(), Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey, Comparator.naturalOrder()))
                .limit(MAX_HEATMAP_CATEGORY_SIZE)
                .map(Map.Entry::getKey)
                .toList();

        Map<String, Integer> xIndex = new HashMap<>();
        for (int i = 0; i < xLabels.size(); i++) {
            xIndex.put(xLabels.get(i), i);
        }

        List<List<Integer>> data = new ArrayList<>();
        for (int y = 0; y < yLabels.size(); y++) {
            String categoryLabel = yLabels.get(y);
            Map<LocalDate, Integer> dayCounter = categoryDayCounts.getOrDefault(categoryLabel, Map.of());
            for (Map.Entry<LocalDate, Integer> dayItem : dayCounter.entrySet()) {
                Integer x = xIndex.get(dayItem.getKey().toString());
                if (x == null) {
                    continue;
                }
                int value = dayItem.getValue() == null ? 0 : dayItem.getValue();
                if (value <= 0) {
                    continue;
                }
                data.add(List.of(x, y, value));
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("xLabels", xLabels);
        result.put("yLabels", yLabels);
        result.put("data", data);
        return ApiResponse.ok(result);
    }

    @GetMapping("/category-trend")
    public ApiResponse<List<Map<String, Object>>> categoryTrend(
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Integer topN,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();
        if (startDate.isAfter(endDate)) {
            LocalDate tmp = startDate;
            startDate = endDate;
            endDate = tmp;
        }
        String targetSubject = normalizeSubject(subject);
        int limit = topN == null ? MAX_TREND_CATEGORY_SIZE : Math.min(Math.max(topN, 1), MAX_HEATMAP_CATEGORY_SIZE);

        List<LocalDate> days = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            days.add(cursor);
            cursor = cursor.plusDays(1);
        }

        Map<String, Integer> totals = new HashMap<>();
        Map<String, Map<LocalDate, Integer>> categoryDayCounter = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (!canViewEvent(login, event)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(event.dept)) {
                continue;
            }
            if (userId != null && !userId.equals(event.ownerUserId)) {
                continue;
            }
            if (event.occurredAt == null || event.occurredAt.isBefore(startDate) || event.occurredAt.isAfter(endDate)) {
                continue;
            }
            if (!matchesSubject(event, targetSubject)) {
                continue;
            }
            String categoryLabel = eventCategoryLabel(event);
            totals.put(categoryLabel, totals.getOrDefault(categoryLabel, 0) + 1);
            Map<LocalDate, Integer> dayCounter = categoryDayCounter.computeIfAbsent(categoryLabel, k -> new HashMap<>());
            dayCounter.put(event.occurredAt, dayCounter.getOrDefault(event.occurredAt, 0) + 1);
        }

        List<String> categories = totals.entrySet().stream()
                .sorted(Comparator
                        .comparing((Map.Entry<String, Integer> item) -> item.getValue(), Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey, Comparator.naturalOrder()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();

        List<Map<String, Object>> rows = new ArrayList<>();
        for (String category : categories) {
            Map<LocalDate, Integer> dayCounter = categoryDayCounter.getOrDefault(category, Map.of());
            List<Map<String, Object>> points = new ArrayList<>();
            for (LocalDate day : days) {
                Map<String, Object> point = new HashMap<>();
                point.put("label", day.toString());
                point.put("value", dayCounter.getOrDefault(day, 0));
                points.add(point);
            }
            Map<String, Object> row = new HashMap<>();
            row.put("id", "cat:" + category);
            row.put("name", category);
            row.put("points", points);
            rows.add(row);
        }
        return ApiResponse.ok(rows);
    }

    @GetMapping("/behavior-dynamics")
    public ApiResponse<List<Map<String, Object>>> behaviorDynamics(
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long userId,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();
        String targetSubject = normalizeSubject(subject);

        Map<String, Integer> counter = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (!canViewEvent(login, event)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(event.dept)) {
                continue;
            }
            if (userId != null && !userId.equals(event.ownerUserId)) {
                continue;
            }
            if (event.occurredAt == null || event.occurredAt.isBefore(startDate) || event.occurredAt.isAfter(endDate)) {
                continue;
            }
            if (!matchesSubject(event, targetSubject)) {
                continue;
            }
            String key = eventCategoryLabel(event);
            counter.put(key, counter.getOrDefault(key, 0) + 1);
        }

        List<Map<String, Object>> rows = counter.entrySet().stream().map(item -> {
            Map<String, Object> row = new HashMap<>();
            row.put("label", item.getKey());
            row.put("value", item.getValue());
            return row;
        }).sorted(Comparator
                .comparing((Map<String, Object> row) -> ((Number) row.get("value")).intValue(), Comparator.reverseOrder())
                .thenComparing(row -> String.valueOf(row.get("label")), Comparator.naturalOrder()))
                .toList();
        return ApiResponse.ok(rows);
    }

    private String normalizeSubject(String subject) {
        if (!StringUtils.hasText(subject)) {
            return "ALL";
        }
        String value = subject.trim().toUpperCase();
        if ("ALL".equals(value) || "STAFF".equals(value) || "MANAGER".equals(value)) {
            return value;
        }
        return "ALL";
    }

    private boolean matchesSubject(EventRecord event, String subject) {
        if (!StringUtils.hasText(subject) || "ALL".equals(subject)) {
            return true;
        }
        UserAccount owner = store.findUserById(event.ownerUserId);
        boolean manager = owner != null && (owner.role == Role.BRANCH_ADMIN || owner.role == Role.DEPT_LEADER);
        if ("MANAGER".equals(subject)) {
            return manager;
        }
        if ("STAFF".equals(subject)) {
            return !manager;
        }
        return true;
    }

    private boolean matchesCategory(EventRecord event, String category) {
        if (!StringUtils.hasText(category)) {
            return true;
        }
        return category.equals(eventCategoryLabel(event));
    }

    private boolean canViewEvent(SessionUser login, EventRecord e) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN) {
            return login.dept.equals(e.dept);
        }
        if (login.role == Role.DEPT_LEADER) {
            return login.dept.equals(e.dept);
        }
        return login.id.equals(e.ownerUserId);
    }

    private String eventCategoryLabel(EventRecord event) {
        if (event == null) {
            return UNCATEGORIZED;
        }

        if (event.ruleId != null && event.ruleId > 0) {
            EventRuleItem rule = store.findEventRuleById(event.ruleId);
            if (rule != null) {
                return buildRuleLabel(rule);
            }
        }

        if (event.categoryId != null && event.categoryId > 0) {
            List<String> path = new ArrayList<>();
            Long cursor = event.categoryId;
            int depth = 0;
            while (cursor != null && cursor > 0 && depth < 20) {
                CategoryItem item = store.findCategoryById(cursor);
                if (item == null || !StringUtils.hasText(item.name)) {
                    break;
                }
                path.add(item.name.trim());
                cursor = item.parentId == null ? 0L : item.parentId;
                depth++;
            }
            if (!path.isEmpty()) {
                java.util.Collections.reverse(path);
                return String.join(" / ", path);
            }
        }
        if (StringUtils.hasText(event.categoryName)) {
            String raw = event.categoryName.trim();
            String[] parts = raw.split("/");
            if (parts.length >= 3) {
                String nature = parts[0].trim().toUpperCase();
                if (EVENT_NATURE_POSITIVE.equals(nature) || EVENT_NATURE_ALERT.equals(nature)) {
                    String major = parts[1].trim();
                    String minor = parts[2].trim();
                    String expectedScope = null;
                    UserAccount owner = event.ownerUserId == null ? null : store.findUserById(event.ownerUserId);
                    if (owner != null) {
                        expectedScope = (owner.role == Role.BRANCH_ADMIN || owner.role == Role.DEPT_LEADER) ? "MANAGER" : "STAFF";
                    }
                    EventRuleItem matched = matchRuleByLegacyTag(nature, major, minor, event.dept, expectedScope);
                    if (matched != null) {
                        return buildRuleLabel(matched);
                    }
                }
            }
            return raw;
        }
        return UNCATEGORIZED;
    }

    private EventRuleItem matchRuleByLegacyTag(String nature, String major, String minor, String dept, String scope) {
        if (!StringUtils.hasText(major) || !StringUtils.hasText(minor)) {
            return null;
        }
        String targetDept = StringUtils.hasText(dept) ? dept.trim() : "";
        return store.listEventRules().stream()
                .filter(rule -> rule != null && rule.enabled)
                .filter(rule -> !StringUtils.hasText(scope) || scope.equalsIgnoreCase(rule.ruleScope))
                .filter(rule -> nature.equalsIgnoreCase(rule.eventNature))
                .filter(rule -> major.equals(StringUtils.hasText(rule.majorCategory) ? rule.majorCategory.trim() : ""))
                .filter(rule -> minor.equals(StringUtils.hasText(rule.minorCategory) ? rule.minorCategory.trim() : ""))
                .sorted((a, b) -> {
                    String deptA = StringUtils.hasText(a.dept) ? a.dept.trim() : "";
                    String deptB = StringUtils.hasText(b.dept) ? b.dept.trim() : "";
                    int scoreA = targetDept.isEmpty() ? (deptA.isEmpty() ? 1 : 0) : (targetDept.equals(deptA) ? 2 : (deptA.isEmpty() ? 1 : 0));
                    int scoreB = targetDept.isEmpty() ? (deptB.isEmpty() ? 1 : 0) : (targetDept.equals(deptB) ? 2 : (deptB.isEmpty() ? 1 : 0));
                    if (scoreA != scoreB) {
                        return Integer.compare(scoreB, scoreA);
                    }
                    return Long.compare(a.id == null ? Long.MAX_VALUE : a.id, b.id == null ? Long.MAX_VALUE : b.id);
                })
                .findFirst()
                .orElse(null);
    }

    private String buildRuleLabel(EventRuleItem rule) {
        String scene = StringUtils.hasText(rule.sceneText) ? rule.sceneText.trim() : "";
        String indicator = StringUtils.hasText(rule.indicatorText) ? rule.indicatorText.trim() : "";
        if (StringUtils.hasText(scene) && StringUtils.hasText(indicator)) {
            return scene + " / " + indicator;
        }
        if (StringUtils.hasText(scene)) {
            return scene;
        }
        if (StringUtils.hasText(indicator)) {
            return indicator;
        }
        String major = StringUtils.hasText(rule.majorCategory) ? rule.majorCategory.trim() : "";
        String minor = StringUtils.hasText(rule.minorCategory) ? rule.minorCategory.trim() : "";
        if (StringUtils.hasText(major) && StringUtils.hasText(minor)) {
            return major + " / " + minor;
        }
        if (StringUtils.hasText(major)) {
            return major;
        }
        if (StringUtils.hasText(minor)) {
            return minor;
        }
        return UNCATEGORIZED;
    }
}
