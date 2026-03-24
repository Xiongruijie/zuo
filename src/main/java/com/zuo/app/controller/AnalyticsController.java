package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.EventRecord;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AccessService access;
    private final InMemoryStore store;

    public AnalyticsController(AccessService access, InMemoryStore store) {
        this.access = access;
        this.store = store;
    }

    @GetMapping("/department-trend")
    public ApiResponse<List<Map<String, Object>>> departmentTrend(
            @RequestParam(required = false) String dept,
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
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        Map<String, Integer> counter = new HashMap<>();

        for (EventRecord e : store.listEvents()) {
            if (!canViewEvent(login, e)) {
                continue;
            }
            if (StringUtils.hasText(dept) && !dept.equals(e.dept)) {
                continue;
            }
            String key = StringUtils.hasText(e.eventType) ? e.eventType : "\u672a\u5206\u7c7b";
            counter.put(key, counter.getOrDefault(key, 0) + 1);
        }

        List<Map<String, Object>> list = counter.entrySet().stream().map(e -> {
            Map<String, Object> row = new HashMap<>();
            row.put("label", e.getKey());
            row.put("value", e.getValue());
            return row;
        }).toList();

        return ApiResponse.ok(list);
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
}
