package com.zuo.app.service;

import com.zuo.app.model.EventRecord;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ScoreService {

    private static final String RESET_DESCRIPTION = "\u7cfb\u7edf\u6267\u884c\u5f53\u6708\u5206\u503c\u91cd\u7f6e";
    private static final String RESET_CATEGORY_NAME = "\u7cfb\u7edf\u64cd\u4f5c";
    private static final String RESET_EVENT_TYPE = "\u6708\u5ea6\u5206\u503c\u91cd\u7f6e";

    private final InMemoryStore store;

    public ScoreService(InMemoryStore store) {
        this.store = store;
    }

    public Map<Long, Double> buildCurrentMonthScoreMap() {
        return buildMonthScoreMap(YearMonth.now());
    }

    public Map<Long, Double> buildMonthScoreMap(YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();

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
            scoreByUser.put(user.id, roundTo1(100 + deltaByUser.getOrDefault(user.id, 0.0)));
        }
        return scoreByUser;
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
                .filter(id -> id != null)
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

    public double roundTo1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
