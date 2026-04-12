package com.zuo.app.service;

import com.zuo.app.model.AppException;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class ScoreService {

    private static final String RESET_DESCRIPTION = "\u7cfb\u7edf\u6267\u884c\u5f53\u6708\u5206\u503c\u91cd\u7f6e";
    private static final String RESET_CATEGORY_NAME = "\u7cfb\u7edf\u64cd\u4f5c";
    private static final String RESET_EVENT_TYPE = "\u6708\u5ea6\u5206\u503c\u91cd\u7f6e";

    private static final String YEAR_SUMMARY_DESCRIPTION_PREFIX = "\u7cfb\u7edf\u6267\u884c\u5e74\u5ea6\u5206\u7ed3\u8f6c\uff1a";
    private static final String YEAR_SUMMARY_CATEGORY_NAME = "\u5e74\u5ea6\u5206\u7ed3\u8f6c";
    private static final String YEAR_SUMMARY_EVENT_TYPE = "\u5e74\u5ea6\u5206\u7ed3\u8f6c";

    private static final String LEGACY_YEAR_SUMMARY_DESCRIPTION_PREFIX = "system annual score carryover: ";
    private static final String LEGACY_YEAR_SUMMARY_CATEGORY_NAME = "system";
    private static final String LEGACY_YEAR_SUMMARY_EVENT_TYPE = "annual-score-carryover";

    private final InMemoryStore store;

    public ScoreService(InMemoryStore store) {
        this.store = store;
    }

    public Map<Long, Double> buildCurrentMonthScoreMap() {
        return buildMonthScoreMap(YearMonth.now());
    }

    public Map<Long, Double> buildCurrentYearScoreMap() {
        return buildYearScoreMap(LocalDate.now().getYear());
    }

    public Map<Long, Double> buildMonthScoreMap(YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        return buildScoreMapBetween(start, end);
    }

    public Map<Long, Double> buildYearScoreMap(int year) {
        if (year < 2000 || year > 9999) {
            throw new AppException(400, "Invalid year");
        }
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        return buildScoreMapBetween(start, end);
    }

    public int summarizeYearAndCarryToNext(int year, SessionUser operator) {
        if (year < 2000 || year > 9999) {
            throw new AppException(400, "Invalid year");
        }
        if (year >= 9999) {
            throw new AppException(400, "Year is out of range");
        }

        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        LocalDate carryDate = LocalDate.of(year + 1, 1, 1);
        String description = yearSummaryDescription(year);

        store.listEvents().stream()
                .filter(event -> event.occurredAt != null && carryDate.equals(event.occurredAt))
                .filter(event -> isYearSummaryEvent(event, description))
                .map(event -> event.id)
                .filter(Objects::nonNull)
                .forEach(store::deleteEvent);

        Map<Long, Double> deltaByUser = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (event.ownerUserId == null || event.occurredAt == null) {
                continue;
            }
            if (event.occurredAt.isBefore(yearStart) || event.occurredAt.isAfter(yearEnd)) {
                continue;
            }
            deltaByUser.put(event.ownerUserId, deltaByUser.getOrDefault(event.ownerUserId, 0.0) + event.scoreDelta);
        }

        int carriedUsers = 0;
        for (UserAccount user : store.listUsers()) {
            if (user.id == null || user.role == Role.ROOT_ADMIN) {
                continue;
            }
            double deviation = deltaByUser.getOrDefault(user.id, 0.0);
            double carryDelta = roundTo1(deviation / 2.0);
            if (Math.abs(carryDelta) < 0.000001) {
                continue;
            }

            EventRecord carryEvent = new EventRecord();
            carryEvent.description = description;
            carryEvent.scoreDelta = carryDelta;
            carryEvent.ownerUserId = user.id;
            carryEvent.ownerName = user.name;
            carryEvent.ownerUsername = user.username;
            carryEvent.branch = user.branch;
            carryEvent.dept = user.dept;
            carryEvent.categoryId = null;
            carryEvent.categoryName = YEAR_SUMMARY_CATEGORY_NAME;
            carryEvent.eventType = YEAR_SUMMARY_EVENT_TYPE;
            carryEvent.occurredAt = carryDate;
            carryEvent.responsibility = operator == null ? null : operator.name;
            store.saveEvent(carryEvent);
            carriedUsers++;
        }

        return carriedUsers;
    }

    public int resetCurrentMonthScores(SessionUser operator) {
        YearMonth currentMonth = YearMonth.now();
        LocalDate start = currentMonth.atDay(1);
        LocalDate end = currentMonth.atEndOfMonth();
        LocalDate today = LocalDate.now();

        // Resetting the month score should also clear this month's warning/commend status records.
        store.deleteWarningStatusesByPrefix(currentMonth + "-");

        List<EventRecord> currentMonthEvents = store.listEvents().stream()
                .filter(event -> event.occurredAt != null)
                .filter(event -> !event.occurredAt.isBefore(start) && !event.occurredAt.isAfter(end))
                .toList();

        currentMonthEvents.stream()
                .filter(this::isMonthResetEvent)
                .map(event -> event.id)
                .filter(Objects::nonNull)
                .forEach(store::deleteEvent);

        Map<Long, Double> deltaByUser = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (event.ownerUserId == null || event.occurredAt == null) {
                continue;
            }
            if (event.occurredAt.isBefore(start) || event.occurredAt.isAfter(end)) {
                continue;
            }
            deltaByUser.put(event.ownerUserId, deltaByUser.getOrDefault(event.ownerUserId, 0.0) + event.scoreDelta);
        }

        for (UserAccount user : store.listUsers()) {
            if (user.id == null) {
                continue;
            }
            double delta = deltaByUser.getOrDefault(user.id, 0.0);
            if (Math.abs(delta) < 0.000001) {
                continue;
            }

            EventRecord resetEvent = new EventRecord();
            resetEvent.description = RESET_DESCRIPTION;
            resetEvent.scoreDelta = -delta;
            resetEvent.ownerUserId = user.id;
            resetEvent.ownerName = user.name;
            resetEvent.ownerUsername = user.username;
            resetEvent.branch = user.branch;
            resetEvent.dept = user.dept;
            resetEvent.categoryId = null;
            resetEvent.categoryName = RESET_CATEGORY_NAME;
            resetEvent.eventType = RESET_EVENT_TYPE;
            resetEvent.occurredAt = today;
            resetEvent.responsibility = operator == null ? null : operator.name;
            store.saveEvent(resetEvent);
        }

        return (int) store.listUsers().stream().filter(user -> user.id != null).count();
    }

    private boolean isMonthResetEvent(EventRecord event) {
        return RESET_EVENT_TYPE.equals(event.eventType)
                && RESET_CATEGORY_NAME.equals(event.categoryName)
                && RESET_DESCRIPTION.equals(event.description);
    }

    private boolean isYearSummaryEvent(EventRecord event, String description) {
        String legacyDescription = LEGACY_YEAR_SUMMARY_DESCRIPTION_PREFIX + extractYearFromDescription(description);
        boolean current = YEAR_SUMMARY_EVENT_TYPE.equals(event.eventType)
                && YEAR_SUMMARY_CATEGORY_NAME.equals(event.categoryName)
                && description.equals(event.description);
        boolean legacy = LEGACY_YEAR_SUMMARY_EVENT_TYPE.equals(event.eventType)
                && LEGACY_YEAR_SUMMARY_CATEGORY_NAME.equals(event.categoryName)
                && legacyDescription.equals(event.description);
        return current || legacy;
    }

    private String yearSummaryDescription(int year) {
        return YEAR_SUMMARY_DESCRIPTION_PREFIX + year + "\u5e74";
    }

    private int extractYearFromDescription(String description) {
        if (description == null) {
            return LocalDate.now().getYear();
        }
        String digits = description.replaceAll("[^0-9]", "");
        if (digits.length() >= 4) {
            try {
                return Integer.parseInt(digits.substring(0, 4));
            } catch (Exception ignore) {
            }
        }
        return LocalDate.now().getYear();
    }

    private Map<Long, Double> buildScoreMapBetween(LocalDate start, LocalDate end) {
        Map<Long, Double> deltaByUser = new HashMap<>();
        for (EventRecord event : store.listEvents()) {
            if (event.ownerUserId == null || event.occurredAt == null) {
                continue;
            }
            if (event.occurredAt.isBefore(start) || event.occurredAt.isAfter(end)) {
                continue;
            }
            deltaByUser.put(event.ownerUserId, deltaByUser.getOrDefault(event.ownerUserId, 0.0) + event.scoreDelta);
        }

        Map<Long, Double> scoreByUser = new HashMap<>();
        for (UserAccount user : store.listUsers()) {
            if (user.id == null) {
                continue;
            }
            scoreByUser.put(user.id, roundTo1(100 + deltaByUser.getOrDefault(user.id, 0.0)));
        }
        return scoreByUser;
    }

    public double roundTo1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
