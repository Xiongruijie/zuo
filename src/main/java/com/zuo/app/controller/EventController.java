package com.zuo.app.controller;

import com.zuo.app.dto.EventImportRow;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.EventRecord;
import com.zuo.app.model.EventRuleItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import com.zuo.app.util.ExcelUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private static final String UNCATEGORIZED = "UNCATEGORIZED";
    private static final double SCORE_MIN = -10.0;
    private static final double SCORE_MAX = 10.0;
    private static final String EVENT_TYPE_STYLE = "STYLE_EVENT";
    private static final String CATEGORY_SCOPE_STAFF = "STAFF";
    private static final String CATEGORY_SCOPE_MANAGER = "MANAGER";
    private static final String CATEGORY_SCOPE_ALL = "ALL";
    private static final String EVENT_NATURE_POSITIVE = "POSITIVE";
    private static final String EVENT_NATURE_ALERT = "ALERT";

    private final InMemoryStore store;
    private final AccessService access;

    public EventController(InMemoryStore store, AccessService access) {
        this.store = store;
        this.access = access;
    }

    @GetMapping
    public ApiResponse<List<EventRecord>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) String dept,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long userId,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        LocalDate startDate = StringUtils.hasText(start) ? LocalDate.parse(start) : null;
        LocalDate endDate = StringUtils.hasText(end) ? LocalDate.parse(end) : null;

        List<EventRecord> list = store.listEvents().stream()
                .filter(e -> canViewEvent(login, e))
                .filter(e -> !StringUtils.hasText(keyword)
                        || (e.description != null && e.description.contains(keyword))
                        || (e.ownerName != null && e.ownerName.contains(keyword)))
                .filter(e -> startDate == null || !e.occurredAt.isBefore(startDate))
                .filter(e -> endDate == null || !e.occurredAt.isAfter(endDate))
                .filter(e -> !StringUtils.hasText(dept) || dept.equals(e.dept))
                .filter(e -> !StringUtils.hasText(category) || category.equals(resolveEventCategoryDisplayName(e)))
                .filter(e -> userId == null || userId.equals(e.ownerUserId))
                .map(this::copyForDisplay)
                .toList();

        return ApiResponse.ok(list);
    }

    @PostMapping
    public ApiResponse<EventRecord> create(@RequestBody EventRecord req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);
        EventRecord saved = createInternal(req, login);
        return ApiResponse.ok("created", saved);
    }

    @PutMapping("/{id}")
    public ApiResponse<EventRecord> update(@PathVariable Long id, @RequestBody EventRecord req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        EventRecord current = store.findEventById(id);
        if (current == null) {
            throw new AppException(404, "event not found");
        }
        assertCanManageEvent(login, current);

        if (StringUtils.hasText(req.description)) {
            current.description = req.description;
        }
        if (req.scoreDelta != 0) {
            assertScoreInRange(req.scoreDelta);
            current.scoreDelta = req.scoreDelta;
        }
        if (req.occurredAt != null) {
            current.occurredAt = req.occurredAt;
        }
        if (StringUtils.hasText(req.responsibility)) {
            current.responsibility = req.responsibility;
        }
        if (req.styleSummaryExample != null) {
            current.styleSummaryExample = normalizeStyleSummaryExample(req.styleSummaryExample);
        }
        if (req.categoryId != null || StringUtils.hasText(req.categoryName)) {
            CategoryItem category = resolveCategory(req.categoryId, req.categoryName);
            UserAccount owner = store.findUserById(current.ownerUserId);
            assertCategoryAllowedForOwner(owner, category);
            if (category == null) {
                current.categoryId = null;
                current.categoryName = null;
                current.ruleId = null;
            } else {
                current.categoryId = category.id;
                current.categoryName = toEventCategoryName(category);
                current.ruleId = null;
            }
        }
        if (req.ruleId != null) {
            EventRuleItem rule = resolveRule(req.ruleId);
            UserAccount owner = store.findUserById(current.ownerUserId);
            assertRuleAllowedForOwner(owner, rule);
            current.categoryId = null;
            current.categoryName = toEventCategoryName(rule);
            current.ruleId = rule.id;
            if (!StringUtils.hasText(current.styleSummaryExample)) {
                current.styleSummaryExample = firstRuleStyleSummary(rule);
            }
        }
        current.eventType = EVENT_TYPE_STYLE;

        store.saveEvent(current);
        return ApiResponse.ok("updated", current);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        EventRecord current = store.findEventById(id);
        if (current == null) {
            throw new AppException(404, "event not found");
        }
        assertCanManageEvent(login, current);

        store.deleteEvent(id);
        return ApiResponse.ok("deleted", null);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importEvents(@RequestParam("file") MultipartFile file, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        List<EventImportRow> rows = ExcelUtil.readEvents(file);
        int success = 0;
        int failed = 0;
        StringBuilder errors = new StringBuilder();

        for (int i = 0; i < rows.size(); i++) {
            EventImportRow row = rows.get(i);
            try {
                UserAccount owner = resolveImportOwner(row);
                assertCanManageOwner(login, owner);

                EventRuleItem rule = resolveImportRule(row, owner);
                CategoryItem category = rule == null ? resolveImportCategory(row) : null;

                EventRecord event = new EventRecord();
                event.description = row.description;
                event.scoreDelta = row.scoreDelta;
                assertScoreInRange(event.scoreDelta);
                event.ownerUserId = owner.id;
                event.ownerName = owner.name;
                event.ownerUsername = owner.username;
                event.branch = owner.branch;
                event.dept = owner.dept;
                event.occurredAt = row.occurredAt == null ? LocalDate.now() : row.occurredAt;
                event.eventType = EVENT_TYPE_STYLE;
                event.responsibility = owner.name;
                event.styleSummaryExample = normalizeStyleSummaryExample(row.styleSummaryExample);

                if (rule != null) {
                    assertRuleAllowedForOwner(owner, rule);
                    event.ruleId = rule.id;
                    event.categoryId = null;
                    event.categoryName = toEventCategoryName(rule);
                    if (!StringUtils.hasText(event.styleSummaryExample)) {
                        event.styleSummaryExample = firstRuleStyleSummary(rule);
                    }
                } else if (category != null) {
                    assertCategoryAllowedForOwner(owner, category);
                    event.categoryId = category.id;
                    event.categoryName = toEventCategoryName(category);
                    event.ruleId = null;
                }

                store.saveEvent(event);
                success++;
            } catch (Exception e) {
                failed++;
                errors.append("row ").append(i + 2).append(": ").append(e.getMessage()).append("; ");
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("failed", failed);
        result.put("errors", errors.toString());
        return ApiResponse.ok("import completed", result);
    }

    private UserAccount resolveImportOwner(EventImportRow row) {
        if (row == null) {
            throw new AppException(400, "owner is required");
        }
        String ownerUsername = trimToNull(row.ownerUsername);
        String ownerDisplayName = trimToNull(row.ownerDisplayName);

        UserAccount owner = null;
        if (StringUtils.hasText(ownerUsername)) {
            owner = store.findUserByUsername(ownerUsername);
        }
        if (owner == null && StringUtils.hasText(ownerDisplayName)) {
            owner = findUserByExactName(ownerDisplayName);
        }
        if (owner == null && StringUtils.hasText(ownerUsername)) {
            // Compatible with files where "责任人" may be filled by姓名而非账号
            owner = findUserByExactName(ownerUsername);
        }
        if (owner == null) {
            throw new AppException(400, "owner account/name does not exist");
        }
        return owner;
    }

    private UserAccount findUserByExactName(String name) {
        if (!StringUtils.hasText(name)) {
            return null;
        }
        String normalized = name.trim();
        List<UserAccount> matches = store.listUsers().stream()
                .filter(item -> item != null && StringUtils.hasText(item.name))
                .filter(item -> normalized.equals(item.name.trim()))
                .toList();
        if (matches.isEmpty()) {
            return null;
        }
        if (matches.size() > 1) {
            throw new AppException(400, "owner name is ambiguous: " + normalized);
        }
        return matches.get(0);
    }

    private EventRuleItem resolveImportRule(EventImportRow row, UserAccount owner) {
        if (row == null || owner == null) {
            return null;
        }
        String major = trimToNull(firstNonBlank(row.majorCategory, row.categoryLevel1));
        String minor = trimToNull(firstNonBlank(row.minorCategory, row.categoryLevel2));
        if (!StringUtils.hasText(major) || !StringUtils.hasText(minor)) {
            return null;
        }

        String expectedScope = isManagerSubject(owner) ? CATEGORY_SCOPE_MANAGER : CATEGORY_SCOPE_STAFF;
        String expectedNature = normalizeImportNature(row.eventNature, row.scoreDelta);

        List<EventRuleItem> matches = store.listEventRules().stream()
                .filter(item -> item != null && item.enabled)
                .filter(item -> expectedScope.equalsIgnoreCase(item.ruleScope))
                .filter(item -> expectedNature.equalsIgnoreCase(item.eventNature))
                .filter(item -> major.equals(trimToNull(item.majorCategory)))
                .filter(item -> minor.equals(trimToNull(item.minorCategory)))
                .filter(item -> {
                    String ruleDept = trimToNull(item.dept);
                    return ruleDept == null || ruleDept.equals(owner.dept);
                })
                .toList();

        if (matches.isEmpty()) {
            throw new AppException(400, "no rule matched: " + major + " / " + minor);
        }
        if (matches.size() > 1) {
            throw new AppException(400, "rule is ambiguous: " + major + " / " + minor);
        }
        return matches.get(0);
    }

    private String normalizeImportNature(String rawNature, double scoreDelta) {
        if (StringUtils.hasText(rawNature)) {
            String value = rawNature.trim().toUpperCase();
            if (EVENT_NATURE_POSITIVE.equals(value)
                    || "POSITIVE".equals(value)
                    || "POS".equals(value)
                    || "\u6b63\u9762".equals(value)
                    || "\u6b63\u9762\u95ee\u9898".equals(value)) {
                return EVENT_NATURE_POSITIVE;
            }
            if (EVENT_NATURE_ALERT.equals(value)
                    || "ALERT".equals(value)
                    || "NEG".equals(value)
                    || "\u82d7\u5934".equals(value)
                    || "\u82d7\u5934\u95ee\u9898".equals(value)
                    || "\u8d1f\u9762".equals(value)
                    || "\u8d1f\u9762\u95ee\u9898".equals(value)) {
                return EVENT_NATURE_ALERT;
            }
            throw new AppException(400, "invalid eventNature: " + rawNature);
        }
        return scoreDelta >= 0 ? EVENT_NATURE_POSITIVE : EVENT_NATURE_ALERT;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private CategoryItem resolveImportCategory(EventImportRow row) {
        if (row == null) {
            return null;
        }
        String level1 = trimToNull(row.categoryLevel1);
        String level2 = trimToNull(row.categoryLevel2);
        String level3 = trimToNull(row.categoryLevel3);
        if (!StringUtils.hasText(level1) && !StringUtils.hasText(level2) && !StringUtils.hasText(level3)) {
            return resolveCategory(null, row.categoryName);
        }

        List<CategoryItem> matches = new ArrayList<>();
        for (CategoryItem candidate : store.listCategories()) {
            if (!isSelectableEventCategory(candidate)) {
                continue;
            }
            List<String> parts = buildCategoryParts(candidate.id);
            if (parts.size() != 3) {
                continue;
            }
            if (level1 != null && !level1.equals(parts.get(0))) {
                continue;
            }
            if (level2 != null && !level2.equals(parts.get(1))) {
                continue;
            }
            if (level3 != null && !level3.equals(parts.get(2))) {
                continue;
            }
            matches.add(candidate);
        }

        if (matches.size() == 1) {
            return matches.get(0);
        }
        if (matches.size() > 1) {
            throw new AppException(400, "category is ambiguous in import row");
        }

        if (StringUtils.hasText(row.categoryName)) {
            return resolveCategory(null, row.categoryName);
        }
        return null;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String normalizeStyleSummaryExample(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() > 500) {
            normalized = normalized.substring(0, 500);
        }
        return normalized;
    }

    private String firstRuleStyleSummary(EventRuleItem rule) {
        if (rule == null) {
            return "";
        }
        String[] values = new String[] {
                rule.styleSummaryExample1,
                rule.styleSummaryExample2,
                rule.styleSummaryExample3,
                rule.styleSummaryExample4,
                rule.styleSummaryExample
        };
        for (String value : values) {
            String normalized = normalizeStyleSummaryExample(value);
            if (StringUtils.hasText(normalized)) {
                return normalized;
            }
        }
        return "";
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=events-template.xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(ExcelUtil.eventTemplate());
    }

    private EventRecord createInternal(EventRecord req, SessionUser login) {
        if (req == null || !StringUtils.hasText(req.description) || req.scoreDelta == 0 || req.ownerUserId == null) {
            throw new AppException(400, "invalid event payload");
        }
        assertScoreInRange(req.scoreDelta);

        UserAccount owner = store.findUserById(req.ownerUserId);
        if (owner == null) {
            throw new AppException(400, "owner does not exist");
        }
        assertCanManageOwner(login, owner);

        EventRuleItem rule = resolveRule(req.ruleId);
        CategoryItem category = rule == null ? resolveCategory(req.categoryId, req.categoryName) : null;
        req.id = null;
        req.ownerName = owner.name;
        req.ownerUsername = owner.username;
        req.branch = owner.branch;
        req.dept = owner.dept;
        req.occurredAt = req.occurredAt == null ? LocalDate.now() : req.occurredAt;
        req.eventType = EVENT_TYPE_STYLE;
        req.styleSummaryExample = normalizeStyleSummaryExample(req.styleSummaryExample);
        assertCategoryAllowedForOwner(owner, category);
        assertRuleAllowedForOwner(owner, rule);

        if (rule != null) {
            req.categoryId = null;
            req.categoryName = toEventCategoryName(rule);
            req.ruleId = rule.id;
            if (!StringUtils.hasText(req.styleSummaryExample)) {
                req.styleSummaryExample = firstRuleStyleSummary(rule);
            }
        } else if (category != null) {
            req.categoryId = category.id;
            req.categoryName = toEventCategoryName(category);
            req.ruleId = null;
        } else {
            req.categoryId = null;
            req.categoryName = null;
            req.ruleId = null;
        }

        return store.saveEvent(req);
    }

    private CategoryItem resolveCategory(Long categoryId, String categoryName) {
        if (categoryId != null) {
            CategoryItem item = store.findCategoryById(categoryId);
            if (item == null) {
                throw new AppException(400, "category does not exist");
            }
            assertEventCategorySelectable(item);
            return item;
        }
        if (!StringUtils.hasText(categoryName)) {
            return null;
        }

        String normalized = categoryName.trim();
        List<CategoryItem> nameMatches = new ArrayList<>();
        for (CategoryItem candidate : store.listCategories()) {
            if (candidate == null || candidate.id == null) {
                continue;
            }
            String path = buildCategoryPath(candidate.id);
            if (normalized.equals(path)) {
                assertEventCategorySelectable(candidate);
                return candidate;
            }
            if (normalized.equals(candidate.name)) {
                nameMatches.add(candidate);
            }
        }
        if (nameMatches.size() == 1) {
            CategoryItem candidate = nameMatches.get(0);
            assertEventCategorySelectable(candidate);
            return candidate;
        }
        if (nameMatches.size() > 1) {
            throw new AppException(400, "category name is ambiguous");
        }
        throw new AppException(400, "category does not exist");
    }

    private void assertCategoryAllowedForOwner(UserAccount owner, CategoryItem category) {
        if (owner == null || category == null || category.id == null) {
            return;
        }
        String scope = store.getCategoryScope(category.id);
        if (!StringUtils.hasText(scope)) {
            scope = CATEGORY_SCOPE_STAFF;
        } else {
            scope = scope.trim().toUpperCase();
            if (!CATEGORY_SCOPE_STAFF.equals(scope)
                    && !CATEGORY_SCOPE_MANAGER.equals(scope)
                    && !CATEGORY_SCOPE_ALL.equals(scope)) {
                scope = CATEGORY_SCOPE_STAFF;
            }
        }
        if (CATEGORY_SCOPE_ALL.equals(scope)) {
            return;
        }
        boolean manager = isManagerSubject(owner);
        if (manager && CATEGORY_SCOPE_MANAGER.equals(scope)) {
            return;
        }
        if (!manager && CATEGORY_SCOPE_STAFF.equals(scope)) {
            return;
        }
        if (manager) {
            throw new AppException(400, "selected category is not for manager events");
        }
        throw new AppException(400, "selected category is not for staff events");
    }

    private boolean isManagerSubject(UserAccount owner) {
        return access.isManagerSubject(owner);
    }

    private void assertEventCategorySelectable(CategoryItem category) {
        if (category == null || category.id == null) {
            throw new AppException(400, "category does not exist");
        }
        if (!category.enabled) {
            throw new AppException(400, "category is disabled");
        }
        int depth = getCategoryDepth(category.id);
        if (depth != 3) {
            throw new AppException(400, "event category must be level-3");
        }
        if (store.hasChildCategory(category.id)) {
            throw new AppException(400, "event category must be leaf node");
        }
    }

    private boolean isSelectableEventCategory(CategoryItem category) {
        if (category == null || category.id == null || !category.enabled) {
            return false;
        }
        if (getCategoryDepth(category.id) != 3) {
            return false;
        }
        return !store.hasChildCategory(category.id);
    }

    private int getCategoryDepth(Long categoryId) {
        int depth = 0;
        Long cursor = categoryId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && cursor > 0) {
            if (!visited.add(cursor)) {
                throw new AppException(400, "category tree cycle detected");
            }
            CategoryItem current = store.findCategoryById(cursor);
            if (current == null) {
                break;
            }
            depth++;
            cursor = current.parentId == null ? 0L : current.parentId;
            if (depth > 20) {
                break;
            }
        }
        return depth;
    }

    private String buildCategoryPath(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return "";
        }
        List<String> parts = buildCategoryParts(categoryId);
        return String.join(" / ", parts);
    }

    private List<String> buildCategoryParts(Long categoryId) {
        List<String> parts = new ArrayList<>();
        if (categoryId == null || categoryId <= 0) {
            return parts;
        }
        Set<Long> visited = new HashSet<>();
        Long cursor = categoryId;
        while (cursor != null && cursor > 0) {
            if (!visited.add(cursor)) {
                break;
            }
            CategoryItem item = store.findCategoryById(cursor);
            if (item == null || !StringUtils.hasText(item.name)) {
                break;
            }
            parts.add(item.name.trim());
            cursor = item.parentId == null ? 0L : item.parentId;
        }
        Collections.reverse(parts);
        return parts;
    }

    private String toEventCategoryName(CategoryItem category) {
        if (category == null) {
            return null;
        }
        String path = buildCategoryPath(category.id);
        return StringUtils.hasText(path) ? path : category.name;
    }

    private String toEventCategoryName(EventRuleItem rule) {
        if (rule == null) {
            return null;
        }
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
        if (StringUtils.hasText(rule.majorCategory) && StringUtils.hasText(rule.minorCategory)) {
            return rule.majorCategory.trim() + " / " + rule.minorCategory.trim();
        }
        if (StringUtils.hasText(rule.majorCategory)) {
            return rule.majorCategory.trim();
        }
        if (StringUtils.hasText(rule.minorCategory)) {
            return rule.minorCategory.trim();
        }
        return null;
    }

    private EventRuleItem resolveRule(Long ruleId) {
        if (ruleId == null || ruleId <= 0) {
            return null;
        }
        EventRuleItem item = store.findEventRuleById(ruleId);
        if (item == null) {
            throw new AppException(400, "rule does not exist");
        }
        if (!item.enabled) {
            throw new AppException(400, "rule is disabled");
        }
        return item;
    }

    private void assertRuleAllowedForOwner(UserAccount owner, EventRuleItem rule) {
        if (owner == null || rule == null) {
            return;
        }
        String expectedScope = isManagerSubject(owner) ? CATEGORY_SCOPE_MANAGER : CATEGORY_SCOPE_STAFF;
        String scope = StringUtils.hasText(rule.ruleScope) ? rule.ruleScope.trim().toUpperCase() : CATEGORY_SCOPE_STAFF;
        if (!expectedScope.equals(scope)) {
            if (CATEGORY_SCOPE_MANAGER.equals(expectedScope)) {
                throw new AppException(400, "selected rule is not for manager events");
            }
            throw new AppException(400, "selected rule is not for staff events");
        }
        String ruleDept = StringUtils.hasText(rule.dept) ? rule.dept.trim() : "";
        if (StringUtils.hasText(ruleDept) && !ruleDept.equals(owner.dept)) {
            throw new AppException(400, "selected rule is not in owner department");
        }
        String nature = StringUtils.hasText(rule.eventNature) ? rule.eventNature.trim().toUpperCase() : EVENT_NATURE_ALERT;
        if (!EVENT_NATURE_POSITIVE.equals(nature) && !EVENT_NATURE_ALERT.equals(nature)) {
            throw new AppException(400, "invalid rule event nature");
        }
    }

    private EventRecord copyForDisplay(EventRecord source) {
        EventRecord target = new EventRecord();
        target.id = source.id;
        target.description = source.description;
        target.scoreDelta = source.scoreDelta;
        target.ownerUserId = source.ownerUserId;
        target.ownerName = source.ownerName;
        target.ownerUsername = source.ownerUsername;
        target.branch = source.branch;
        target.dept = source.dept;
        target.categoryId = source.categoryId;
        target.categoryName = resolveEventCategoryDisplayName(source);
        target.ruleId = source.ruleId;
        target.eventType = source.eventType;
        target.occurredAt = source.occurredAt;
        target.responsibility = source.responsibility;
        target.styleSummaryExample = source.styleSummaryExample;
        return target;
    }

    private String resolveEventCategoryDisplayName(EventRecord event) {
        if (event == null) {
            return UNCATEGORIZED;
        }
        if (event.categoryId != null && event.categoryId > 0) {
            String path = buildCategoryPath(event.categoryId);
            if (StringUtils.hasText(path)) {
                return path;
            }
        }
        if (StringUtils.hasText(event.categoryName)) {
            return event.categoryName;
        }
        return UNCATEGORIZED;
    }

    private void assertScoreInRange(double value) {
        if (value < SCORE_MIN || value > SCORE_MAX) {
            throw new AppException(400, "score must be between -10 and 10");
        }
    }

    private void assertCanManageEvent(SessionUser login, EventRecord event) {
        if (event == null || event.ownerUserId == null) {
            throw new AppException(400, "event owner is missing");
        }
        UserAccount owner = store.findUserById(event.ownerUserId);
        if (owner == null) {
            throw new AppException(400, "event owner does not exist");
        }
        assertCanManageOwner(login, owner);
    }

    private void assertCanManageOwner(SessionUser login, UserAccount owner) {
        if (isManagerSubject(owner) && !access.canManageManagerQuant(login)) {
            throw new AppException(403, "no permission to manage manager events");
        }
        if (access.canManageUser(login, owner)) {
            return;
        }
        throw new AppException(403, "no permission to manage this account");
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
