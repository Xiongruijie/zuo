package com.zuo.app.service;

import com.zuo.app.model.CaptchaItem;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.EventRecord;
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

    private final boolean demoMode;
    private final JdbcTemplate jdbc;

    private final Map<String, CaptchaItem> captchas = new ConcurrentHashMap<>();

    private final AtomicLong demoUserSeq = new AtomicLong(1000);
    private final AtomicLong demoCategorySeq = new AtomicLong(2000);
    private final AtomicLong demoEventSeq = new AtomicLong(3000);
    private final AtomicLong demoFeedbackSeq = new AtomicLong(4000);

    private final Map<Long, UserAccount> demoUsers = new ConcurrentHashMap<>();
    private final Map<Long, CategoryItem> demoCategories = new ConcurrentHashMap<>();
    private final Map<Long, EventRecord> demoEvents = new ConcurrentHashMap<>();
    private final Map<Long, FeedbackRecord> demoFeedbacks = new ConcurrentHashMap<>();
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
        if (demoMode) {
            return demoUsers.values().stream().filter(u -> u.username.equals(username)).findFirst().orElse(null);
        }
        return queryOne("""
                select id, username, password, name, role, branch_name, dept_name, enabled
                from sys_user
                where username = ?
                """, userMapper(), username);
    }

    public boolean existsUsername(String username) {
        if (demoMode) {
            return demoUsers.values().stream().anyMatch(u -> u.username.equals(username));
        }
        Integer count = jdbc.queryForObject("select count(1) from sys_user where username = ?", Integer.class, username);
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
            return;
        }
        jdbc.update("delete from category where id = ?", id);
    }

    public List<EventRecord> listEvents() {
        if (demoMode) {
            List<EventRecord> list = new ArrayList<>(demoEvents.values());
            list.sort(Comparator.comparing((EventRecord e) -> e.occurredAt).reversed().thenComparing(e -> e.id, Comparator.reverseOrder()));
            return list;
        }
        return jdbc.query("""
                select id, description, score_delta, owner_user_id, owner_name, owner_username,
                       branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility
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
                       branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility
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
                                                branch_name, dept_name, category_id, category_name, event_type, occurred_at, responsibility)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                            branch_name = ?, dept_name = ?, category_id = ?, category_name = ?, event_type = ?, occurred_at = ?, responsibility = ?
                        where id = ?
                        """, ps -> {
            bindEvent(ps, event);
            ps.setLong(13, event.id);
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
    }

    private void initDemoData() {
        String orgBranch = "技术保障部党总支";
        String runDept = "运行保障室";
        String maintainDept = "装备维护室";

        UserAccount root = newUser("root", "123456", "技术保障部党总支管理员", Role.ROOT_ADMIN, orgBranch, "党总支办公室");
        UserAccount runAdmin = newUser("branch", "123456", "运行保障室管理员", Role.BRANCH_ADMIN, orgBranch, runDept);
        UserAccount maintainAdmin = newUser("branch2", "123456", "装备维护室管理员", Role.BRANCH_ADMIN, orgBranch, maintainDept);
        UserAccount runStaff = newUser("staff", "123456", "运行保障室员工甲", Role.STAFF, orgBranch, runDept);
        UserAccount maintainStaff = newUser("staff2", "123456", "装备维护室员工乙", Role.STAFF, orgBranch, maintainDept);

        saveUser(root);
        saveUser(runAdmin);
        saveUser(maintainAdmin);
        saveUser(runStaff);
        saveUser(maintainStaff);

        CategoryItem positive = new CategoryItem();
        positive.name = "正面事件";
        positive.parentId = 0L;
        positive.sort = 1;
        positive.enabled = true;
        saveCategory(positive);

        CategoryItem negative = new CategoryItem();
        negative.name = "负面事件";
        negative.parentId = 0L;
        negative.sort = 2;
        negative.enabled = true;
        saveCategory(negative);

        CategoryItem service = new CategoryItem();
        service.name = "服务群众";
        service.parentId = positive.id;
        service.sort = 1;
        service.enabled = true;
        saveCategory(service);

        CategoryItem discipline = new CategoryItem();
        discipline.name = "纪律作风";
        discipline.parentId = negative.id;
        discipline.sort = 1;
        discipline.enabled = true;
        saveCategory(discipline);

        saveEvent(newEvent("主动加班完成专项任务", 5, runStaff, "正面事件", service.name, service.id, LocalDate.now().minusDays(14)));
        saveEvent(newEvent("服务投诉处理不及时", -8, runStaff, "负面事件", discipline.name, discipline.id, LocalDate.now().minusDays(10)));
        saveEvent(newEvent("设备巡检计划提前完成", 4, maintainAdmin, "正面事件", service.name, service.id, LocalDate.now().minusDays(7)));
        saveEvent(newEvent("考勤纪律执行不到位", -5, runStaff, "负面事件", discipline.name, discipline.id, LocalDate.now().minusDays(3)));
        saveEvent(newEvent("设备维护记录填报延迟", -6, maintainStaff, "负面事件", discipline.name, discipline.id, LocalDate.now().minusDays(2)));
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

    private EventRecord newEvent(String description, double score, UserAccount owner, String eventType, String categoryName, Long categoryId, LocalDate day) {
        EventRecord event = new EventRecord();
        event.description = description;
        event.scoreDelta = score;
        event.ownerUserId = owner.id;
        event.ownerName = owner.name;
        event.ownerUsername = owner.username;
        event.branch = owner.branch;
        event.dept = owner.dept;
        event.eventType = eventType;
        event.categoryName = categoryName;
        event.categoryId = categoryId;
        event.occurredAt = day;
        event.responsibility = owner.name;
        return event;
    }
}
