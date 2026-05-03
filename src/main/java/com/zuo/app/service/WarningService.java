package com.zuo.app.service;

import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.model.WarningConfig;
import com.zuo.app.model.WarningItem;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class WarningService {

    private static final String ALERT_THRESHOLD_KEY = "warning.alert.threshold";
    private static final String WARNING_THRESHOLD_KEY = "warning.warning.threshold";
    private static final String COMMEND_THRESHOLD_KEY = "warning.commend.threshold";

    private static final double DEFAULT_ALERT_THRESHOLD = 80.0;
    private static final double DEFAULT_WARNING_THRESHOLD = 90.0;
    private static final double DEFAULT_COMMEND_THRESHOLD = 110.0;

    private final InMemoryStore store;
    private final ScoreService scoreService;
    private final AccessService accessService;

    public WarningService(InMemoryStore store, ScoreService scoreService, AccessService accessService) {
        this.store = store;
        this.scoreService = scoreService;
        this.accessService = accessService;
    }

    public List<WarningItem> calculateWarnings(SessionUser viewer) {
        WarningConfig config = getConfig();
        Map<Long, Double> scoreMap = scoreService.buildCurrentMonthScoreMap();
        List<WarningItem> warnings = new ArrayList<>();

        for (UserAccount user : store.listUsers()) {
            if (user.id == null || user.role == Role.ROOT_ADMIN) {
                continue;
            }

            double monthScore = scoreMap.getOrDefault(user.id, 100.0);
            if (monthScore <= config.alertThreshold) {
                warnings.add(buildUserWarning(
                        warningKey("alert", user.id),
                        "alert",
                        user,
                        monthScore,
                        "\u5f53\u6708\u5206\u503c " + formatNum(monthScore) + " \u4f4e\u4e8e\u6216\u7b49\u4e8e\u544a\u8b66\u9608\u503c " + formatNum(config.alertThreshold)
                ));
                continue;
            }
            if (monthScore <= config.warningThreshold) {
                warnings.add(buildUserWarning(
                        warningKey("warning", user.id),
                        "warning",
                        user,
                        monthScore,
                        "\u5f53\u6708\u5206\u503c " + formatNum(monthScore) + " \u4f4e\u4e8e\u6216\u7b49\u4e8e\u9884\u8b66\u9608\u503c " + formatNum(config.warningThreshold)
                ));
                continue;
            }
            if (monthScore >= config.commendThreshold) {
                warnings.add(buildUserWarning(
                        warningKey("commend", user.id),
                        "commend",
                        user,
                        monthScore,
                        "\u5f53\u6708\u5206\u503c " + formatNum(monthScore) + " \u9ad8\u4e8e\u6216\u7b49\u4e8e\u8868\u5f70\u9608\u503c " + formatNum(config.commendThreshold)
                ));
            }
        }

        List<WarningItem> filtered = warnings.stream().filter(w -> canView(viewer, w)).toList();
        List<WarningItem> sorted = new ArrayList<>(filtered);
        sorted.sort(
                Comparator.comparingInt((WarningItem item) -> levelOrder(item.level))
                        .thenComparingDouble(this::sortScore)
                        .thenComparing((WarningItem item) -> item.generatedAt, Comparator.reverseOrder())
                        .thenComparing(item -> item.key)
        );
        return sorted;
    }

    public WarningConfig getConfig() {
        WarningConfig config = new WarningConfig();
        config.alertThreshold = readThreshold(ALERT_THRESHOLD_KEY, DEFAULT_ALERT_THRESHOLD);
        config.warningThreshold = readThreshold(WARNING_THRESHOLD_KEY, DEFAULT_WARNING_THRESHOLD);
        config.commendThreshold = readThreshold(COMMEND_THRESHOLD_KEY, DEFAULT_COMMEND_THRESHOLD);
        return config;
    }

    public WarningConfig updateConfig(WarningConfig config) {
        validateConfig(config);
        store.upsertSystemSetting(ALERT_THRESHOLD_KEY, String.valueOf(config.alertThreshold));
        store.upsertSystemSetting(WARNING_THRESHOLD_KEY, String.valueOf(config.warningThreshold));
        store.upsertSystemSetting(COMMEND_THRESHOLD_KEY, String.valueOf(config.commendThreshold));
        return getConfig();
    }

    public void updateStatus(String key, String status) {
        store.upsertWarningStatus(key, status);
    }

    private void validateConfig(WarningConfig config) {
        if (config == null) {
            throw new AppException(400, "\u9884\u8b66\u9608\u503c\u4e0d\u80fd\u4e3a\u7a7a");
        }
        if (!Double.isFinite(config.alertThreshold) || !Double.isFinite(config.warningThreshold) || !Double.isFinite(config.commendThreshold)) {
            throw new AppException(400, "\u9884\u8b66\u9608\u503c\u5fc5\u987b\u4e3a\u6709\u6548\u6570\u5b57");
        }
        if (config.alertThreshold >= config.warningThreshold) {
            throw new AppException(400, "\u544a\u8b66\u9608\u503c\u5fc5\u987b\u4f4e\u4e8e\u9884\u8b66\u9608\u503c");
        }
        if (config.warningThreshold >= 100) {
            throw new AppException(400, "\u9884\u8b66\u9608\u503c\u5fc5\u987b\u4f4e\u4e8e100");
        }
        if (config.alertThreshold >= 100) {
            throw new AppException(400, "\u544a\u8b66\u9608\u503c\u5fc5\u987b\u4f4e\u4e8e100");
        }
        if (config.commendThreshold <= 100) {
            throw new AppException(400, "\u8868\u5f70\u9608\u503c\u5fc5\u987b\u9ad8\u4e8e100");
        }
    }

    private WarningItem buildUserWarning(String key, String level, UserAccount user, double currentScore, String reason) {
        WarningItem item = new WarningItem();
        item.key = key;
        item.level = level;
        item.targetType = "USER";
        item.targetUserId = user.id;
        item.targetName = user.name;
        item.branch = user.branch;
        item.dept = user.dept;
        item.currentScore = scoreService.roundTo1(currentScore);
        item.reason = reason;
        item.generatedAt = LocalDateTime.now();
        item.status = defaultStatus(store.getWarningStatus(key));
        return item;
    }

    private boolean canView(SessionUser viewer, WarningItem warning) {
        if (viewer.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (viewer.role == Role.BRANCH_ADMIN || viewer.role == Role.DEPT_LEADER) {
            if (warning == null || warning.targetUserId == null) {
                return false;
            }
            UserAccount target = store.findUserById(warning.targetUserId);
            if (target == null) {
                return false;
            }
            return accessService.canManageUser(viewer, target);
        }
        return "USER".equals(warning.targetType) && viewer.id.equals(warning.targetUserId);
    }

    private String defaultStatus(String status) {
        return status == null || status.isBlank() ? "pending" : status;
    }

    private double readThreshold(String key, double defaultValue) {
        String raw = store.getSystemSetting(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ignore) {
            return defaultValue;
        }
    }

    private int levelOrder(String level) {
        if ("alert".equals(level)) {
            return 0;
        }
        if ("warning".equals(level)) {
            return 1;
        }
        if ("commend".equals(level)) {
            return 2;
        }
        return 9;
    }

    private String warningKey(String level, Long userId) {
        return YearMonth.now() + "-" + level + "-" + userId;
    }

    private double sortScore(WarningItem item) {
        if (item.currentScore == null) {
            return Double.MAX_VALUE;
        }
        if ("commend".equals(item.level)) {
            return -item.currentScore;
        }
        return item.currentScore;
    }

    private String formatNum(double num) {
        if (num == (long) num) {
            return String.valueOf((long) num);
        }
        return String.format("%.1f", num);
    }
}
