package com.zuo.app.controller;

import com.zuo.app.model.AppException;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.EventRuleItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/phase-summary")
public class PhaseSummaryController {

    private static final String EVENT_NATURE_POSITIVE = "POSITIVE";
    private static final String EVENT_NATURE_ALERT = "ALERT";

    private final AccessService access;
    private final InMemoryStore store;

    public PhaseSummaryController(AccessService access, InMemoryStore store) {
        this.access = access;
        this.store = store;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportSummary(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String dept,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        if (login.role != Role.ROOT_ADMIN && login.role != Role.BRANCH_ADMIN && login.role != Role.DEPT_LEADER) {
            throw new AppException(403, "no permission");
        }

        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : LocalDate.now().minusDays(30);
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : LocalDate.now();
        if (startDate.isAfter(endDate)) {
            LocalDate tmp = startDate;
            startDate = endDate;
            endDate = tmp;
        }

        String targetDept = StringUtils.hasText(dept) ? dept.trim() : "";
        if (login.role != Role.ROOT_ADMIN) {
            targetDept = login.dept;
        }
        final LocalDate finalStartDate = startDate;
        final LocalDate finalEndDate = endDate;
        final String finalTargetDept = targetDept;

        List<EventRecord> rows = store.listEvents().stream()
                .filter(event -> canViewEvent(login, event))
                .filter(event -> event != null && event.occurredAt != null)
                .filter(event -> !event.occurredAt.isBefore(finalStartDate) && !event.occurredAt.isAfter(finalEndDate))
                .filter(event -> !StringUtils.hasText(finalTargetDept) || finalTargetDept.equals(event.dept))
                .toList();

        String reportText = buildReportText(rows, startDate, endDate, targetDept);
        String fileName = String.format("阶段总结_%s_%s.txt", startDate, endDate);
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        byte[] bytes = reportText.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                .body(bytes);
    }

    private String buildReportText(List<EventRecord> rows, LocalDate startDate, LocalDate endDate, String dept) {
        int total = rows.size();
        int positiveCount = 0;
        int alertCount = 0;
        double totalScore = 0;

        Map<Long, OwnerStat> ownerStats = new HashMap<>();
        Map<String, Integer> labelCounter = new HashMap<>();

        for (EventRecord row : rows) {
            String nature = resolveEventNature(row);
            if (EVENT_NATURE_POSITIVE.equals(nature)) {
                positiveCount++;
            } else {
                alertCount++;
            }
            totalScore += row.scoreDelta;

            OwnerStat owner = ownerStats.computeIfAbsent(row.ownerUserId, k -> {
                OwnerStat item = new OwnerStat();
                item.ownerName = StringUtils.hasText(row.ownerName) ? row.ownerName : "-";
                item.dept = StringUtils.hasText(row.dept) ? row.dept : "-";
                return item;
            });
            owner.total += 1;
            owner.score += row.scoreDelta;
            if (EVENT_NATURE_POSITIVE.equals(nature)) {
                owner.positive += 1;
            } else {
                owner.alert += 1;
            }

            String label = resolveEventLabel(row);
            labelCounter.put(label, labelCounter.getOrDefault(label, 0) + 1);
        }

        List<OwnerStat> ownerList = new ArrayList<>(ownerStats.values());
        ownerList.sort(Comparator
                .comparingInt((OwnerStat item) -> item.total).reversed()
                .thenComparing(item -> item.ownerName, String::compareTo));

        List<Map.Entry<String, Integer>> topLabels = new ArrayList<>(labelCounter.entrySet());
        topLabels.sort(Comparator
                .comparingInt((Map.Entry<String, Integer> item) -> item.getValue()).reversed()
                .thenComparing(Map.Entry::getKey));
        if (topLabels.size() > 10) {
            topLabels = topLabels.subList(0, 10);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("作风量化阶段总结").append("\n");
        sb.append("统计范围：").append(startDate).append(" 至 ").append(endDate).append("\n");
        sb.append("统计对象：").append(StringUtils.hasText(dept) ? dept : "全部科室").append("\n");
        sb.append("生成时间：").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n\n");

        sb.append("一、总体情况").append("\n");
        sb.append("1. 事件总数：").append(total).append("\n");
        sb.append("2. 正面问题：").append(positiveCount).append("\n");
        sb.append("3. 苗头问题：").append(alertCount).append("\n");
        sb.append("4. 量化值合计：").append(formatScore(totalScore)).append("\n\n");

        sb.append("二、人员情况（按事件数降序）").append("\n");
        if (ownerList.isEmpty()) {
            sb.append("当前统计范围内暂无事件数据。").append("\n\n");
        } else {
            int index = 1;
            for (OwnerStat item : ownerList) {
                sb.append(index++)
                        .append(". ")
                        .append(item.ownerName)
                        .append("（").append(item.dept).append("）")
                        .append("：事件").append(item.total)
                        .append("，正面").append(item.positive)
                        .append("，苗头").append(item.alert)
                        .append("，量化值").append(formatScore(item.score))
                        .append("\n");
            }
            sb.append("\n");
        }

        sb.append("三、高频事件（识别场景 / 考核指标）").append("\n");
        if (topLabels.isEmpty()) {
            sb.append("暂无高频事件。").append("\n");
        } else {
            int index = 1;
            for (Map.Entry<String, Integer> item : topLabels) {
                sb.append(index++)
                        .append(". ")
                        .append(item.getKey())
                        .append("：")
                        .append(item.getValue())
                        .append("次")
                        .append("\n");
            }
        }
        return sb.toString();
    }

    private boolean canViewEvent(SessionUser login, EventRecord event) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN || login.role == Role.DEPT_LEADER) {
            return login.dept.equals(event.dept);
        }
        return login.id.equals(event.ownerUserId);
    }

    private String resolveEventNature(EventRecord event) {
        if (event == null) {
            return EVENT_NATURE_POSITIVE;
        }
        if (event.ruleId != null && event.ruleId > 0) {
            EventRuleItem rule = store.findEventRuleById(event.ruleId);
            if (rule != null && StringUtils.hasText(rule.eventNature)) {
                return EVENT_NATURE_ALERT.equalsIgnoreCase(rule.eventNature) ? EVENT_NATURE_ALERT : EVENT_NATURE_POSITIVE;
            }
        }
        String category = StringUtils.hasText(event.categoryName) ? event.categoryName.trim() : "";
        if (category.contains("/")) {
            String first = category.split("/")[0].trim().toUpperCase();
            if (EVENT_NATURE_ALERT.equals(first)) {
                return EVENT_NATURE_ALERT;
            }
            if (EVENT_NATURE_POSITIVE.equals(first)) {
                return EVENT_NATURE_POSITIVE;
            }
        }
        return event.scoreDelta >= 0 ? EVENT_NATURE_POSITIVE : EVENT_NATURE_ALERT;
    }

    private String resolveEventLabel(EventRecord event) {
        if (event == null) {
            return "未分类";
        }
        if (event.ruleId != null && event.ruleId > 0) {
            EventRuleItem rule = store.findEventRuleById(event.ruleId);
            if (rule != null) {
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
            }
        }
        if (StringUtils.hasText(event.categoryName)) {
            return event.categoryName.trim();
        }
        return "未分类";
    }

    private String formatScore(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format("%.1f", value);
    }

    private static class OwnerStat {
        String ownerName;
        String dept;
        int total;
        int positive;
        int alert;
        double score;
    }
}
