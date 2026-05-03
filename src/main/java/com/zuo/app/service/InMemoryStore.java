package com.zuo.app.service;

import com.zuo.app.model.CaptchaItem;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.EventRuleItem;
import com.zuo.app.model.FeedbackRecord;
import com.zuo.app.model.Role;
import com.zuo.app.model.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class InMemoryStore {

    private static final String RULE_SCOPE_STAFF = "STAFF";
    private static final String RULE_SCOPE_MANAGER = "MANAGER";
    private static final String EVENT_NATURE_POSITIVE = "POSITIVE";
    private static final String EVENT_NATURE_ALERT = "ALERT";
    private static final String RULE_TABLE_STAFF_POSITIVE = "event_rule_staff_positive";
    private static final String RULE_TABLE_STAFF_ALERT = "event_rule_staff_alert";
    private static final String RULE_TABLE_MANAGER_POSITIVE = "event_rule_manager_positive";
    private static final String RULE_TABLE_MANAGER_ALERT = "event_rule_manager_alert";

    private final boolean demoMode;
    private final JdbcTemplate jdbc;

    private final Map<String, CaptchaItem> captchas = new ConcurrentHashMap<>();

    private final AtomicLong demoUserSeq = new AtomicLong(1000);
    private final AtomicLong demoCategorySeq = new AtomicLong(2000);
    private final AtomicLong demoEventSeq = new AtomicLong(3000);
    private final AtomicLong demoFeedbackSeq = new AtomicLong(4000);
    private final AtomicLong demoEventRuleSeq = new AtomicLong(5000);

    private final Map<Long, UserAccount> demoUsers = new ConcurrentHashMap<>();
    private final Map<Long, CategoryItem> demoCategories = new ConcurrentHashMap<>();
    private final Map<Long, EventRecord> demoEvents = new ConcurrentHashMap<>();
    private final Map<Long, FeedbackRecord> demoFeedbacks = new ConcurrentHashMap<>();
    private final Map<Long, EventRuleItem> demoEventRules = new ConcurrentHashMap<>();
    private final Map<String, String> demoWarningStatus = new ConcurrentHashMap<>();
    private final Map<String, String> demoSystemSettings = new ConcurrentHashMap<>();

    public InMemoryStore(
            @Value("${app.demo-mode:false}") boolean demoMode,
            JdbcTemplate jdbc
    ) {
        this.demoMode = demoMode;
        this.jdbc = jdbc;
        if (!demoMode) {
            initRuntimeTables();
        }
        if (demoMode) {
            initDemoData();
        }
    }

    public boolean isDemoMode() {
        return demoMode;
    }

    public void putCaptcha(CaptchaItem captcha) {
        captchas.put(captcha.id, captcha);
    }

    public void removeCaptcha(String captchaId) {
        captchas.remove(captchaId);
    }

    public CaptchaItem findCaptcha(String id) {
        CaptchaItem captcha = captchas.get(id);
        if (captcha == null) {
            return null;
        }
        if (captcha.expireAt.isBefore(LocalDateTime.now())) {
            captchas.remove(id);
            return null;
        }
        return captcha;
    }

    public List<UserAccount> listUsers() {
        if (demoMode) {
            List<UserAccount> list = new ArrayList<>(demoUsers.values());
            list.sort(Comparator.comparing(u -> u.id));
            return list;
        }
        return jdbc.query("""
                select id, username, password, name, role, branch_name, dept_name, enabled
                from sys_user
                order by id
                """, userMapper());
    }

    public UserAccount findUserById(Long id) {
        if (demoMode) {
            return demoUsers.get(id);
        }
        return queryOne("""
                select id, username, password, name, role, branch_name, dept_name, enabled
                from sys_user
                where id = ?
                """, userMapper(), id);
    }

    public UserAccount findUserByUsername(String username) {
        if (username == null) {
            return null;
        }
        String normalized = username.trim();
        if (demoMode) {
            return demoUsers.values().stream()
                    .filter(u -> u != null && u.username != null && u.username.equalsIgnoreCase(normalized))
                    .findFirst()
                    .orElse(null);
        }
        return queryOne("""
                select id, username, password, name, role, branch_name, dept_name, enabled
                from sys_user
                where upper(username) = upper(?)
                order by case when username = ? then 0 else 1 end, id
                limit 1
                """, userMapper(), normalized, normalized);
    }

    public boolean existsUsername(String username) {
        if (username == null) {
            return false;
        }
        String normalized = username.trim();
        if (demoMode) {
            return demoUsers.values().stream().anyMatch(u -> u != null && u.username != null && u.username.equalsIgnoreCase(normalized));
        }
        Integer count = jdbc.queryForObject("select count(1) from sys_user where upper(username) = upper(?)", Integer.class, normalized);
        return count != null && count > 0;
    }

    public UserAccount saveUser(UserAccount user) {
        if (demoMode) {
            if (user.id == null) {
                user.id = demoUserSeq.incrementAndGet();
            }
            demoUsers.put(user.id, user);
            return user;
        }

        if (user.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into sys_user(username, password, name, role, branch_name, dept_name, enabled)
                        values (?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, user.username);
                ps.setString(2, user.password);
                ps.setString(3, user.name);
                ps.setString(4, user.role.name());
                ps.setString(5, user.branch);
                ps.setString(6, user.dept);
                ps.setBoolean(7, user.enabled);
                return ps;
            }, keyHolder);
            user.id = keyHolder.getKey().longValue();
            return user;
        }

        jdbc.update("""
                        update sys_user
                        set username = ?, password = ?, name = ?, role = ?, branch_name = ?, dept_name = ?, enabled = ?
                        where id = ?
                        """,
                user.username, user.password, user.name, user.role.name(), user.branch, user.dept, user.enabled, user.id);
        return user;
    }

    public void deleteUser(Long id) {
        if (demoMode) {
            demoUsers.remove(id);
            return;
        }
        jdbc.update("delete from sys_user where id = ?", id);
    }

    public boolean hasEventByUserId(Long userId) {
        if (demoMode) {
            return demoEvents.values().stream().anyMatch(e -> userId.equals(e.ownerUserId));
        }
        Integer count = jdbc.queryForObject("select count(1) from style_event where owner_user_id = ?", Integer.class, userId);
        return count != null && count > 0;
    }

    public List<CategoryItem> listCategories() {
        if (demoMode) {
            List<CategoryItem> list = new ArrayList<>(demoCategories.values());
            list.sort(Comparator.comparing((CategoryItem c) -> c.sort).thenComparing(c -> c.id));
            return list;
        }
        return jdbc.query("""
                select id, name, parent_id, sort_no, enabled
                from category
                order by sort_no, id
                """, categoryMapper());
    }

    public CategoryItem findCategoryById(Long id) {
        if (demoMode) {
            return demoCategories.get(id);
        }
        return queryOne("""
                select id, name, parent_id, sort_no, enabled
                from category
                where id = ?
                """, categoryMapper(), id);
    }

    public CategoryItem findCategoryByName(String name) {
        if (demoMode) {
            return demoCategories.values().stream().filter(c -> c.name.equals(name)).findFirst().orElse(null);
        }
        return queryOne("""
                select id, name, parent_id, sort_no, enabled
                from category
                where name = ?
                """, categoryMapper(), name);
    }

    public CategoryItem saveCategory(CategoryItem item) {
        if (demoMode) {
            if (item.id == null) {
                item.id = demoCategorySeq.incrementAndGet();
            }
            if (item.parentId == null) {
                item.parentId = 0L;
            }
            demoCategories.put(item.id, item);
            return item;
        }

        if (item.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(
                        "insert into category(name, parent_id, sort_no, enabled) values (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS
                );
                ps.setString(1, item.name);
                ps.setLong(2, item.parentId == null ? 0L : item.parentId);
                ps.setInt(3, item.sort);
                ps.setBoolean(4, item.enabled);
                return ps;
            }, keyHolder);
            item.id = keyHolder.getKey().longValue();
            return item;
        }

        jdbc.update("""
                        update category
                        set name = ?, parent_id = ?, sort_no = ?, enabled = ?
                        where id = ?
                        """,
                item.name,
                item.parentId == null ? 0L : item.parentId,
                item.sort,
                item.enabled,
                item.id
        );
        return item;
    }

    public boolean hasEventByCategoryId(Long categoryId) {
        if (demoMode) {
            return demoEvents.values().stream().anyMatch(e -> categoryId.equals(e.categoryId));
        }
        Integer count = jdbc.queryForObject("select count(1) from style_event where category_id = ?", Integer.class, categoryId);
        return count != null && count > 0;
    }

    public boolean hasChildCategory(Long parentId) {
        if (demoMode) {
            return demoCategories.values().stream().anyMatch(c -> parentId.equals(c.parentId));
        }
        Integer count = jdbc.queryForObject("select count(1) from category where parent_id = ?", Integer.class, parentId);
        return count != null && count > 0;
    }

    public void deleteCategory(Long id) {
        if (demoMode) {
            demoCategories.remove(id);
            deleteCategoryScope(id);
            return;
        }
        // Keep historical event category names unchanged while removing category master data.
        // Only detach numeric category_id reference to allow category deletion safely.
        jdbc.update("update style_event set category_id = null where category_id = ?", id);
        jdbc.update("delete from category where id = ?", id);
        deleteCategoryScope(id);
    }

    public List<EventRecord> listEvents() {
        if (demoMode) {
            List<EventRecord> list = new ArrayList<>(demoEvents.values());
            list.sort(Comparator.comparing((EventRecord e) -> e.occurredAt).reversed().thenComparing(e -> e.id, Comparator.reverseOrder()));
            return list;
        }
        return jdbc.query("""
                select id, description, score_delta, owner_user_id, owner_name, owner_username,
                       branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility, style_summary_example
                from style_event
                order by occurred_at desc, id desc
                """, eventMapper());
    }

    public EventRecord findEventById(Long id) {
        if (demoMode) {
            return demoEvents.get(id);
        }
        return queryOne("""
                select id, description, score_delta, owner_user_id, owner_name, owner_username,
                       branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility, style_summary_example
                from style_event
                where id = ?
                """, eventMapper(), id);
    }

    public EventRecord saveEvent(EventRecord event) {
        if (demoMode) {
            if (event.id == null) {
                event.id = demoEventSeq.incrementAndGet();
            }
            demoEvents.put(event.id, event);
            return event;
        }

        if (event.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into style_event(description, score_delta, owner_user_id, owner_name, owner_username,
                                                branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility, style_summary_example)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                bindEvent(ps, event);
                return ps;
            }, keyHolder);
            event.id = keyHolder.getKey().longValue();
            return event;
        }

        jdbc.update("""
                        update style_event
                        set description = ?, score_delta = ?, owner_user_id = ?, owner_name = ?, owner_username = ?,
                            branch_name = ?, dept_name = ?, category_id = ?, category_name = ?, event_type = ?, occurred_at = ?, responsibility = ?, style_summary_example = ?
                        where id = ?
                        """, ps -> {
            bindEvent(ps, event);
            ps.setLong(14, event.id);
        });
        return event;
    }

    public void deleteEvent(Long id) {
        if (demoMode) {
            demoEvents.remove(id);
            return;
        }
        jdbc.update("delete from style_event where id = ?", id);
    }

    public List<EventRuleItem> listEventRules() {
        if (demoMode) {
            List<EventRuleItem> list = new ArrayList<>(demoEventRules.values());
            list.sort(Comparator
                    .comparing((EventRuleItem item) -> item.ruleScope == null ? "" : item.ruleScope)
                    .thenComparing(item -> item.eventNature == null ? "" : item.eventNature)
                    .thenComparing(item -> item.dept == null ? "" : item.dept)
                    .thenComparingInt(item -> item.sort)
                    .thenComparing(item -> item.id == null ? Long.MAX_VALUE : item.id));
            return list;
        }
        return jdbc.query("""
                select id, rule_scope, event_nature, dept_name, major_category, minor_category,
                       scene_text, indicator_text, score_hint,
                       style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                       style_summary_example, sort_no, enabled
                from (
                  select id, 'STAFF' as rule_scope, 'POSITIVE' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_staff_positive
                  union all
                  select id, 'STAFF' as rule_scope, 'ALERT' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_staff_alert
                  union all
                  select id, 'MANAGER' as rule_scope, 'POSITIVE' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_manager_positive
                  union all
                  select id, 'MANAGER' as rule_scope, 'ALERT' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_manager_alert
                ) all_rules
                order by rule_scope, event_nature, dept_name, sort_no, id
                """, eventRuleMapper());
    }

    public EventRuleItem findEventRuleById(Long id) {
        if (demoMode) {
            return demoEventRules.get(id);
        }
        if (id == null || id <= 0) {
            return null;
        }
        return queryOne("""
                select id, rule_scope, event_nature, dept_name, major_category, minor_category,
                       scene_text, indicator_text, score_hint,
                       style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                       style_summary_example, sort_no, enabled
                from (
                  select id, 'STAFF' as rule_scope, 'POSITIVE' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_staff_positive where id = ?
                  union all
                  select id, 'STAFF' as rule_scope, 'ALERT' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_staff_alert where id = ?
                  union all
                  select id, 'MANAGER' as rule_scope, 'POSITIVE' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_manager_positive where id = ?
                  union all
                  select id, 'MANAGER' as rule_scope, 'ALERT' as event_nature, dept_name, major_category, minor_category,
                         scene_text, indicator_text, score_hint,
                         style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4,
                         style_summary_example, sort_no, enabled
                  from event_rule_manager_alert where id = ?
                ) all_rules
                limit 1
                """, eventRuleMapper(), id, id, id, id);
    }

    public EventRuleItem saveEventRule(EventRuleItem item) {
        if (demoMode) {
            if (item.id == null) {
                item.id = demoEventRuleSeq.incrementAndGet();
            }
            demoEventRules.put(item.id, item);
            return item;
        }

        String targetTable = resolveRuleTable(item.ruleScope, item.eventNature);
        if (item.id == null) {
            item.id = nextEventRuleId();
            String sql = "insert into " + targetTable + """
                    (id, dept_name, major_category, minor_category, scene_text, indicator_text, score_hint,
                     style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4, style_summary_example,
                     sort_no, enabled)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(sql);
                bindEventRule(ps, item);
                return ps;
            });
            return item;
        }

        String sourceTable = findEventRuleTableById(item.id);
        if (sourceTable == null) {
            String sql = "insert into " + targetTable + """
                    (id, dept_name, major_category, minor_category, scene_text, indicator_text, score_hint,
                     style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4, style_summary_example,
                     sort_no, enabled)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(sql);
                bindEventRule(ps, item);
                return ps;
            });
            return item;
        }

        if (!sourceTable.equals(targetTable)) {
            jdbc.update("delete from " + sourceTable + " where id = ?", item.id);
            String sql = "insert into " + targetTable + """
                    (id, dept_name, major_category, minor_category, scene_text, indicator_text, score_hint,
                     style_summary_example_1, style_summary_example_2, style_summary_example_3, style_summary_example_4, style_summary_example,
                     sort_no, enabled)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(sql);
                bindEventRule(ps, item);
                return ps;
            });
            return item;
        }

        String updateSql = "update " + targetTable + """
                set dept_name = ?, major_category = ?, minor_category = ?, scene_text = ?, indicator_text = ?,
                    score_hint = ?, style_summary_example_1 = ?, style_summary_example_2 = ?, style_summary_example_3 = ?,
                    style_summary_example_4 = ?, style_summary_example = ?, sort_no = ?, enabled = ?
                where id = ?
                """;
        jdbc.update(updateSql, ps -> {
            bindEventRuleUpdate(ps, item);
            ps.setLong(14, item.id);
        });
        return item;
    }

    public void deleteEventRule(Long id) {
        if (demoMode) {
            demoEventRules.remove(id);
            return;
        }
        String table = findEventRuleTableById(id);
        if (table == null) {
            return;
        }
        jdbc.update("delete from " + table + " where id = ?", id);
    }

    public void clearEventRules(String ruleScope, String eventNature, String dept) {
        if (demoMode) {
            demoEventRules.entrySet().removeIf(entry -> {
                EventRuleItem item = entry.getValue();
                if (item == null) {
                    return false;
                }
                return equalsIgnoreCase(item.ruleScope, ruleScope)
                        && equalsIgnoreCase(item.eventNature, eventNature)
                        && equalsNullableTrimmed(item.dept, dept);
            });
            return;
        }

        String table = resolveRuleTable(ruleScope, eventNature);
        if (dept == null || dept.isBlank()) {
            jdbc.update(
                    "delete from " + table + " where dept_name is null or dept_name = ''"
            );
            return;
        }
        jdbc.update(
                "delete from " + table + " where dept_name = ?",
                dept
        );
    }

    public List<FeedbackRecord> listFeedbacks() {
        if (demoMode) {
            List<FeedbackRecord> list = new ArrayList<>(demoFeedbacks.values());
            list.sort(Comparator.comparing((FeedbackRecord f) -> f.createdAt).reversed().thenComparing(f -> f.id, Comparator.reverseOrder()));
            return list;
        }
        return jdbc.query("""
                select id, anonymous, reporter_name, reporter_contact, content, branch_name, created_at, status
                from feedback
                order by created_at desc, id desc
                """, feedbackMapper());
    }

    public FeedbackRecord findFeedbackById(Long id) {
        if (demoMode) {
            return demoFeedbacks.get(id);
        }
        return queryOne("""
                select id, anonymous, reporter_name, reporter_contact, content, branch_name, created_at, status
                from feedback
                where id = ?
                """, feedbackMapper(), id);
    }

    public FeedbackRecord saveFeedback(FeedbackRecord feedback) {
        if (demoMode) {
            if (feedback.id == null) {
                feedback.id = demoFeedbackSeq.incrementAndGet();
            }
            demoFeedbacks.put(feedback.id, feedback);
            return feedback;
        }

        if (feedback.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into feedback(anonymous, reporter_name, reporter_contact, content, branch_name, created_at, status)
                        values (?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setBoolean(1, feedback.anonymous);
                ps.setString(2, feedback.reporterName);
                ps.setString(3, feedback.reporterContact);
                ps.setString(4, feedback.content);
                ps.setString(5, feedback.branch);
                ps.setTimestamp(6, Timestamp.valueOf(feedback.createdAt == null ? LocalDateTime.now() : feedback.createdAt));
                ps.setString(7, feedback.status);
                return ps;
            }, keyHolder);
            feedback.id = keyHolder.getKey().longValue();
            return feedback;
        }

        jdbc.update("""
                        update feedback
                        set anonymous = ?, reporter_name = ?, reporter_contact = ?, content = ?, branch_name = ?, created_at = ?, status = ?
                        where id = ?
                        """,
                feedback.anonymous,
                feedback.reporterName,
                feedback.reporterContact,
                feedback.content,
                feedback.branch,
                Timestamp.valueOf(feedback.createdAt == null ? LocalDateTime.now() : feedback.createdAt),
                feedback.status,
                feedback.id
        );
        return feedback;
    }

    public String getWarningStatus(String warningKey) {
        if (demoMode) {
            return demoWarningStatus.get(warningKey);
        }
        return queryOne("select status from warning_status where warning_key = ?", (rs, rowNum) -> rs.getString("status"), warningKey);
    }

    public void upsertWarningStatus(String warningKey, String status) {
        if (demoMode) {
            demoWarningStatus.put(warningKey, status);
            return;
        }
        int updated = jdbc.update("update warning_status set status = ?, updated_at = now() where warning_key = ?", status, warningKey);
        if (updated == 0) {
            jdbc.update("insert into warning_status(warning_key, status, updated_at) values (?, ?, now())", warningKey, status);
        }
    }

    public void deleteWarningStatusesByPrefix(String warningKeyPrefix) {
        if (warningKeyPrefix == null || warningKeyPrefix.isBlank()) {
            return;
        }
        if (demoMode) {
            demoWarningStatus.keySet().removeIf(key -> key != null && key.startsWith(warningKeyPrefix));
            return;
        }
        jdbc.update("delete from warning_status where warning_key like concat(?, '%')", warningKeyPrefix);
    }

    public String getSystemSetting(String settingKey) {
        if (demoMode) {
            return demoSystemSettings.get(settingKey);
        }
        return queryOne(
                "select setting_value from system_setting where setting_key = ?",
                (rs, rowNum) -> rs.getString("setting_value"),
                settingKey
        );
    }

    public void upsertSystemSetting(String settingKey, String settingValue) {
        if (demoMode) {
            demoSystemSettings.put(settingKey, settingValue);
            return;
        }
        int updated = jdbc.update(
                "update system_setting set setting_value = ?, updated_at = now() where setting_key = ?",
                settingValue,
                settingKey
        );
        if (updated == 0) {
            jdbc.update(
                    "insert into system_setting(setting_key, setting_value, updated_at) values (?, ?, now())",
                    settingKey,
                    settingValue
            );
        }
    }

    public void deleteSystemSetting(String settingKey) {
        if (settingKey == null || settingKey.isBlank()) {
            return;
        }
        if (demoMode) {
            demoSystemSettings.remove(settingKey);
            return;
        }
        jdbc.update("delete from system_setting where setting_key = ?", settingKey);
    }

    public String getCategoryScope(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return null;
        }
        return getSystemSetting("category.scope." + categoryId);
    }

    public void upsertCategoryScope(Long categoryId, String scope) {
        if (categoryId == null || categoryId <= 0 || scope == null || scope.isBlank()) {
            return;
        }
        upsertSystemSetting("category.scope." + categoryId, scope);
    }

    public void deleteCategoryScope(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return;
        }
        deleteSystemSetting("category.scope." + categoryId);
    }

    private RowMapper<UserAccount> userMapper() {
        return (rs, rowNum) -> {
            UserAccount user = new UserAccount();
            user.id = rs.getLong("id");
            user.username = rs.getString("username");
            user.password = rs.getString("password");
            user.name = rs.getString("name");
            user.role = Role.valueOf(rs.getString("role"));
            user.branch = rs.getString("branch_name");
            user.dept = rs.getString("dept_name");
            user.enabled = rs.getBoolean("enabled");
            return user;
        };
    }

    private RowMapper<CategoryItem> categoryMapper() {
        return (rs, rowNum) -> {
            CategoryItem item = new CategoryItem();
            item.id = rs.getLong("id");
            item.name = rs.getString("name");
            item.parentId = rs.getLong("parent_id");
            item.sort = rs.getInt("sort_no");
            item.enabled = rs.getBoolean("enabled");
            return item;
        };
    }

    private RowMapper<EventRecord> eventMapper() {
        return (rs, rowNum) -> {
            EventRecord event = new EventRecord();
            event.id = rs.getLong("id");
            event.description = rs.getString("description");
            event.scoreDelta = rs.getDouble("score_delta");
            event.ownerUserId = rs.getLong("owner_user_id");
            event.ownerName = rs.getString("owner_name");
            event.ownerUsername = rs.getString("owner_username");
            event.branch = rs.getString("branch_name");
            event.dept = rs.getString("dept_name");
            long cid = rs.getLong("category_id");
            event.categoryId = rs.wasNull() ? null : cid;
            event.categoryName = rs.getString("category_name");
            event.eventType = rs.getString("event_type");
            Date occurred = rs.getDate("occurred_at");
            event.occurredAt = occurred == null ? LocalDate.now() : occurred.toLocalDate();
            event.responsibility = rs.getString("responsibility");
            event.styleSummaryExample = rs.getString("style_summary_example");
            return event;
        };
    }

    private RowMapper<FeedbackRecord> feedbackMapper() {
        return (rs, rowNum) -> {
            FeedbackRecord item = new FeedbackRecord();
            item.id = rs.getLong("id");
            item.anonymous = rs.getBoolean("anonymous");
            item.reporterName = rs.getString("reporter_name");
            item.reporterContact = rs.getString("reporter_contact");
            item.content = rs.getString("content");
            item.branch = rs.getString("branch_name");
            Timestamp created = rs.getTimestamp("created_at");
            item.createdAt = created == null ? null : created.toLocalDateTime();
            item.status = rs.getString("status");
            return item;
        };
    }

    private RowMapper<EventRuleItem> eventRuleMapper() {
        return (rs, rowNum) -> {
            EventRuleItem item = new EventRuleItem();
            item.id = rs.getLong("id");
            item.ruleScope = rs.getString("rule_scope");
            item.eventNature = rs.getString("event_nature");
            item.dept = rs.getString("dept_name");
            item.majorCategory = rs.getString("major_category");
            item.minorCategory = rs.getString("minor_category");
            item.sceneText = rs.getString("scene_text");
            item.indicatorText = rs.getString("indicator_text");
            item.scoreHint = rs.getString("score_hint");
            item.styleSummaryExample1 = rs.getString("style_summary_example_1");
            item.styleSummaryExample2 = rs.getString("style_summary_example_2");
            item.styleSummaryExample3 = rs.getString("style_summary_example_3");
            item.styleSummaryExample4 = rs.getString("style_summary_example_4");
            item.styleSummaryExample = firstNonBlank(
                    item.styleSummaryExample1,
                    item.styleSummaryExample2,
                    item.styleSummaryExample3,
                    item.styleSummaryExample4,
                    rs.getString("style_summary_example")
            );
            item.sort = rs.getInt("sort_no");
            item.enabled = rs.getBoolean("enabled");
            return item;
        };
    }

    private <T> T queryOne(String sql, RowMapper<T> mapper, Object... args) {
        try {
            return jdbc.queryForObject(sql, mapper, args);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    private void initRuntimeTables() {
        jdbc.execute("""
                create table if not exists system_setting (
                  setting_key varchar(100) not null,
                  setting_value varchar(500) not null,
                  updated_at datetime not null,
                  primary key (setting_key)
                ) engine=InnoDB default charset=utf8mb4
                """);
        createEventRuleTable(RULE_TABLE_STAFF_POSITIVE);
        createEventRuleTable(RULE_TABLE_STAFF_ALERT);
        createEventRuleTable(RULE_TABLE_MANAGER_POSITIVE);
        createEventRuleTable(RULE_TABLE_MANAGER_ALERT);
        ensureColumnExists("style_event", "style_summary_example", "alter table style_event add column style_summary_example varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_POSITIVE, "style_summary_example", "alter table " + RULE_TABLE_STAFF_POSITIVE + " add column style_summary_example varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_ALERT, "style_summary_example", "alter table " + RULE_TABLE_STAFF_ALERT + " add column style_summary_example varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_POSITIVE, "style_summary_example", "alter table " + RULE_TABLE_MANAGER_POSITIVE + " add column style_summary_example varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_ALERT, "style_summary_example", "alter table " + RULE_TABLE_MANAGER_ALERT + " add column style_summary_example varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_POSITIVE, "style_summary_example_1", "alter table " + RULE_TABLE_STAFF_POSITIVE + " add column style_summary_example_1 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_POSITIVE, "style_summary_example_2", "alter table " + RULE_TABLE_STAFF_POSITIVE + " add column style_summary_example_2 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_POSITIVE, "style_summary_example_3", "alter table " + RULE_TABLE_STAFF_POSITIVE + " add column style_summary_example_3 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_POSITIVE, "style_summary_example_4", "alter table " + RULE_TABLE_STAFF_POSITIVE + " add column style_summary_example_4 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_ALERT, "style_summary_example_1", "alter table " + RULE_TABLE_STAFF_ALERT + " add column style_summary_example_1 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_ALERT, "style_summary_example_2", "alter table " + RULE_TABLE_STAFF_ALERT + " add column style_summary_example_2 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_ALERT, "style_summary_example_3", "alter table " + RULE_TABLE_STAFF_ALERT + " add column style_summary_example_3 varchar(500) null");
        ensureColumnExists(RULE_TABLE_STAFF_ALERT, "style_summary_example_4", "alter table " + RULE_TABLE_STAFF_ALERT + " add column style_summary_example_4 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_POSITIVE, "style_summary_example_1", "alter table " + RULE_TABLE_MANAGER_POSITIVE + " add column style_summary_example_1 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_POSITIVE, "style_summary_example_2", "alter table " + RULE_TABLE_MANAGER_POSITIVE + " add column style_summary_example_2 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_POSITIVE, "style_summary_example_3", "alter table " + RULE_TABLE_MANAGER_POSITIVE + " add column style_summary_example_3 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_POSITIVE, "style_summary_example_4", "alter table " + RULE_TABLE_MANAGER_POSITIVE + " add column style_summary_example_4 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_ALERT, "style_summary_example_1", "alter table " + RULE_TABLE_MANAGER_ALERT + " add column style_summary_example_1 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_ALERT, "style_summary_example_2", "alter table " + RULE_TABLE_MANAGER_ALERT + " add column style_summary_example_2 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_ALERT, "style_summary_example_3", "alter table " + RULE_TABLE_MANAGER_ALERT + " add column style_summary_example_3 varchar(500) null");
        ensureColumnExists(RULE_TABLE_MANAGER_ALERT, "style_summary_example_4", "alter table " + RULE_TABLE_MANAGER_ALERT + " add column style_summary_example_4 varchar(500) null");
    }

    private void bindEvent(PreparedStatement ps, EventRecord event) throws java.sql.SQLException {
        ps.setString(1, event.description);
        ps.setDouble(2, event.scoreDelta);
        ps.setLong(3, event.ownerUserId);
        ps.setString(4, event.ownerName);
        ps.setString(5, event.ownerUsername);
        ps.setString(6, event.branch);
        ps.setString(7, event.dept);
        if (event.categoryId == null) {
            ps.setNull(8, java.sql.Types.BIGINT);
        } else {
            ps.setLong(8, event.categoryId);
        }
        ps.setString(9, event.categoryName);
        ps.setString(10, event.eventType);
        ps.setDate(11, Date.valueOf(event.occurredAt));
        ps.setString(12, event.responsibility);
        ps.setString(13, event.styleSummaryExample);
    }

    private void bindEventRule(PreparedStatement ps, EventRuleItem item) throws java.sql.SQLException {
        ps.setLong(1, item.id == null ? 0L : item.id);
        if (item.dept == null || item.dept.isBlank()) {
            ps.setNull(2, java.sql.Types.VARCHAR);
        } else {
            ps.setString(2, item.dept);
        }
        ps.setString(3, item.majorCategory);
        ps.setString(4, item.minorCategory);
        ps.setString(5, item.sceneText);
        ps.setString(6, item.indicatorText);
        ps.setString(7, item.scoreHint);
        ps.setString(8, item.styleSummaryExample1);
        ps.setString(9, item.styleSummaryExample2);
        ps.setString(10, item.styleSummaryExample3);
        ps.setString(11, item.styleSummaryExample4);
        ps.setString(12, firstNonBlank(
                item.styleSummaryExample1,
                item.styleSummaryExample2,
                item.styleSummaryExample3,
                item.styleSummaryExample4,
                item.styleSummaryExample
        ));
        ps.setInt(13, item.sort <= 0 ? 1 : item.sort);
        ps.setBoolean(14, item.enabled);
    }

    private void bindEventRuleUpdate(PreparedStatement ps, EventRuleItem item) throws java.sql.SQLException {
        if (item.dept == null || item.dept.isBlank()) {
            ps.setNull(1, java.sql.Types.VARCHAR);
        } else {
            ps.setString(1, item.dept);
        }
        ps.setString(2, item.majorCategory);
        ps.setString(3, item.minorCategory);
        ps.setString(4, item.sceneText);
        ps.setString(5, item.indicatorText);
        ps.setString(6, item.scoreHint);
        ps.setString(7, item.styleSummaryExample1);
        ps.setString(8, item.styleSummaryExample2);
        ps.setString(9, item.styleSummaryExample3);
        ps.setString(10, item.styleSummaryExample4);
        ps.setString(11, firstNonBlank(
                item.styleSummaryExample1,
                item.styleSummaryExample2,
                item.styleSummaryExample3,
                item.styleSummaryExample4,
                item.styleSummaryExample
        ));
        ps.setInt(12, item.sort <= 0 ? 1 : item.sort);
        ps.setBoolean(13, item.enabled);
    }

    private void createEventRuleTable(String tableName) {
        String sql = String.format("""
                create table if not exists %s (
                  id bigint not null,
                  dept_name varchar(128) null,
                  major_category varchar(128) not null,
                  minor_category varchar(128) not null,
                  scene_text varchar(500) null,
                  indicator_text varchar(500) null,
                  score_hint varchar(200) null,
                  style_summary_example_1 varchar(500) null,
                  style_summary_example_2 varchar(500) null,
                  style_summary_example_3 varchar(500) null,
                  style_summary_example_4 varchar(500) null,
                  style_summary_example varchar(500) null,
                  sort_no int not null default 1,
                  enabled tinyint(1) not null default 1,
                  created_at datetime not null default current_timestamp,
                  updated_at datetime not null default current_timestamp on update current_timestamp,
                  primary key (id),
                  key idx_event_rule_dept (dept_name),
                  key idx_event_rule_sort (sort_no)
                ) engine=InnoDB default charset=utf8mb4
                """, tableName);
        jdbc.execute(sql);
    }

    private void ensureColumnExists(String tableName, String columnName, String alterSql) {
        Integer count = jdbc.queryForObject("""
                select count(1)
                from information_schema.columns
                where table_schema = database() and table_name = ? and column_name = ?
                """, Integer.class, tableName, columnName);
        if (count == null || count <= 0) {
            jdbc.execute(alterSql);
        }
    }

    private String resolveRuleTable(String ruleScope, String eventNature) {
        String scope = (ruleScope == null ? "" : ruleScope.trim()).toUpperCase();
        String nature = (eventNature == null ? "" : eventNature.trim()).toUpperCase();
        if (RULE_SCOPE_STAFF.equals(scope) && EVENT_NATURE_POSITIVE.equals(nature)) {
            return RULE_TABLE_STAFF_POSITIVE;
        }
        if (RULE_SCOPE_STAFF.equals(scope) && EVENT_NATURE_ALERT.equals(nature)) {
            return RULE_TABLE_STAFF_ALERT;
        }
        if (RULE_SCOPE_MANAGER.equals(scope) && EVENT_NATURE_POSITIVE.equals(nature)) {
            return RULE_TABLE_MANAGER_POSITIVE;
        }
        if (RULE_SCOPE_MANAGER.equals(scope) && EVENT_NATURE_ALERT.equals(nature)) {
            return RULE_TABLE_MANAGER_ALERT;
        }
        throw new IllegalArgumentException("Unknown rule scope/nature: " + ruleScope + "/" + eventNature);
    }

    private Long nextEventRuleId() {
        Long max = jdbc.queryForObject("""
                select coalesce(max(id), 0) as max_id
                from (
                  select max(id) as id from event_rule_staff_positive
                  union all
                  select max(id) as id from event_rule_staff_alert
                  union all
                  select max(id) as id from event_rule_manager_positive
                  union all
                  select max(id) as id from event_rule_manager_alert
                ) t
                """, Long.class);
        return (max == null ? 0L : max) + 1L;
    }

    private String findEventRuleTableById(Long id) {
        if (id == null || id <= 0) {
            return null;
        }
        if (existsRuleInTable(RULE_TABLE_STAFF_POSITIVE, id)) return RULE_TABLE_STAFF_POSITIVE;
        if (existsRuleInTable(RULE_TABLE_STAFF_ALERT, id)) return RULE_TABLE_STAFF_ALERT;
        if (existsRuleInTable(RULE_TABLE_MANAGER_POSITIVE, id)) return RULE_TABLE_MANAGER_POSITIVE;
        if (existsRuleInTable(RULE_TABLE_MANAGER_ALERT, id)) return RULE_TABLE_MANAGER_ALERT;
        return null;
    }

    private boolean existsRuleInTable(String tableName, Long id) {
        Integer count = jdbc.queryForObject(
                "select count(1) from " + tableName + " where id = ?",
                Integer.class,
                id
        );
        return count != null && count > 0;
    }

    private boolean equalsIgnoreCase(String a, String b) {
        String left = a == null ? "" : a.trim();
        String right = b == null ? "" : b.trim();
        return left.equalsIgnoreCase(right);
    }

    private boolean equalsNullableTrimmed(String a, String b) {
        String left = a == null ? "" : a.trim();
        String right = b == null ? "" : b.trim();
        return left.equals(right);
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null) {
                String normalized = value.trim();
                if (!normalized.isEmpty()) {
                    return normalized;
                }
            }
        }
        return "";
    }

    private void initDemoData() {
        String orgBranch = "tech-support-branch";
        String runDept = "operations-office";
        String maintainDept = "maintenance-office";

        UserAccount root = newUser("root", "123456", "root-admin", Role.ROOT_ADMIN, orgBranch, "branch-office");
        UserAccount runAdmin = newUser("branch", "123456", "operations-admin", Role.BRANCH_ADMIN, orgBranch, runDept);
        UserAccount maintainAdmin = newUser("branch2", "123456", "maintenance-admin", Role.BRANCH_ADMIN, orgBranch, maintainDept);
        UserAccount runStaff = newUser("staff", "123456", "operations-staff-a", Role.STAFF, orgBranch, runDept);
        UserAccount maintainStaff = newUser("staff2", "123456", "maintenance-staff-b", Role.STAFF, orgBranch, maintainDept);

        saveUser(root);
        saveUser(runAdmin);
        saveUser(maintainAdmin);
        saveUser(runStaff);
        saveUser(maintainStaff);
    }

    private UserAccount newUser(String username, String password, String name, Role role, String branch, String dept) {
        UserAccount user = new UserAccount();
        user.username = username;
        user.password = password;
        user.name = name;
        user.role = role;
        user.branch = branch;
        user.dept = dept;
        user.enabled = true;
        return user;
    }

}

