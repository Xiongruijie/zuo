package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.EventRuleItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import com.zuo.app.util.ExcelUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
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

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/event-rules")
public class EventRuleController {

    private static final String RULE_SCOPE_STAFF = "STAFF";
    private static final String RULE_SCOPE_MANAGER = "MANAGER";
    private static final String EVENT_NATURE_POSITIVE = "POSITIVE";
    private static final String EVENT_NATURE_ALERT = "ALERT";

    private final InMemoryStore store;
    private final AccessService access;

    public EventRuleController(InMemoryStore store, AccessService access) {
        this.store = store;
        this.access = access;
    }

    @GetMapping
    public ApiResponse<List<EventRuleItem>> list(
            @RequestParam(name = "ruleScope", required = false) String ruleScope,
            @RequestParam(name = "eventNature", required = false) String eventNature,
            @RequestParam(name = "dept", required = false) String dept,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        String normalizedScope = normalizeScopeOptional(ruleScope);
        String normalizedNature = normalizeNatureOptional(eventNature);
        String normalizedDept = normalizeDept(dept);

        List<EventRuleItem> list = store.listEventRules().stream()
                .filter(Objects::nonNull)
                .filter(item -> canManageRule(login, item))
                .filter(item -> normalizedScope == null || normalizedScope.equals(item.ruleScope))
                .filter(item -> normalizedNature == null || normalizedNature.equals(item.eventNature))
                .filter(item -> normalizedDept == null || normalizedDept.equals(normalizeDept(item.dept)))
                .map(this::copyRule)
                .sorted(ruleComparator())
                .toList();
        return ApiResponse.ok(list);
    }

    @GetMapping("/available")
    public ApiResponse<List<EventRuleItem>> listAvailable(
            @RequestParam("ruleScope") String ruleScope,
            @RequestParam("eventNature") String eventNature,
            @RequestParam(name = "ownerUserId", required = false) Long ownerUserId,
            @RequestParam(name = "dept", required = false) String dept,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        String normalizedScope = normalizeScopeRequired(ruleScope);
        String normalizedNature = normalizeNatureRequired(eventNature);

        UserAccount owner = ownerUserId == null ? null : store.findUserById(ownerUserId);
        if (ownerUserId != null && owner == null) {
            throw new AppException(400, "Owner does not exist");
        }
        if (owner != null) {
            assertCanManageOwner(login, owner);
            String ownerScope = owner.role == Role.BRANCH_ADMIN || owner.role == Role.DEPT_LEADER
                    ? RULE_SCOPE_MANAGER
                    : RULE_SCOPE_STAFF;
            if (!ownerScope.equals(normalizedScope)) {
                throw new AppException(400, "Rule scope does not match owner role");
            }
        }
        if (login.role == Role.BRANCH_ADMIN && !RULE_SCOPE_STAFF.equals(normalizedScope)) {
            throw new AppException(403, "Branch admin can only use STAFF rules");
        }

        final String targetDept = login.role == Role.BRANCH_ADMIN
                ? normalizeDept(login.dept)
                : (owner != null ? normalizeDept(owner.dept) : normalizeDept(dept));

        List<EventRuleItem> list = store.listEventRules().stream()
                .filter(Objects::nonNull)
                .filter(item -> item.enabled)
                .filter(item -> normalizedScope.equals(normalizeScopeOptional(item.ruleScope)))
                .filter(item -> normalizedNature.equals(normalizeNatureOptional(item.eventNature)))
                .filter(item -> matchesDeptForUsage(item.dept, targetDept))
                .map(this::copyRule)
                .sorted(ruleComparator())
                .toList();
        return ApiResponse.ok(list);
    }

    @PostMapping
    public ApiResponse<EventRuleItem> create(@RequestBody EventRuleItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        EventRuleItem item = new EventRuleItem();
        item.id = null;
        item.ruleScope = req == null ? null : req.ruleScope;
        item.eventNature = req == null ? null : req.eventNature;
        item.dept = req == null ? null : req.dept;
        item.majorCategory = req == null ? null : req.majorCategory;
        item.minorCategory = req == null ? null : req.minorCategory;
        item.sceneText = req == null ? null : req.sceneText;
        item.indicatorText = req == null ? null : req.indicatorText;
        item.scoreHint = req == null ? null : req.scoreHint;
        item.sort = req == null ? 0 : req.sort;
        item.enabled = req == null || req.enabled;

        normalizeForSave(item, login);
        if (item.sort <= 0) {
            item.sort = nextSort(item.ruleScope, item.eventNature, item.dept);
        }
        EventRuleItem saved = store.saveEventRule(item);
        return ApiResponse.ok("created", copyRule(saved));
    }

    @PutMapping("/{id}")
    public ApiResponse<EventRuleItem> update(@PathVariable Long id, @RequestBody EventRuleItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        EventRuleItem current = store.findEventRuleById(id);
        if (current == null) {
            throw new AppException(404, "Rule not found");
        }
        if (!canManageRule(login, current)) {
            throw new AppException(403, "No permission to update this rule");
        }
        if (req == null) {
            throw new AppException(400, "Invalid payload");
        }

        EventRuleItem item = new EventRuleItem();
        item.id = id;
        item.ruleScope = req.ruleScope;
        item.eventNature = req.eventNature;
        item.dept = req.dept;
        item.majorCategory = req.majorCategory;
        item.minorCategory = req.minorCategory;
        item.sceneText = req.sceneText;
        item.indicatorText = req.indicatorText;
        item.scoreHint = req.scoreHint;
        item.sort = req.sort <= 0 ? current.sort : req.sort;
        item.enabled = req.enabled;

        normalizeForSave(item, login);
        EventRuleItem saved = store.saveEventRule(item);
        return ApiResponse.ok("updated", copyRule(saved));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        EventRuleItem current = store.findEventRuleById(id);
        if (current == null) {
            throw new AppException(404, "Rule not found");
        }
        if (!canManageRule(login, current)) {
            throw new AppException(403, "No permission to delete this rule");
        }
        store.deleteEventRule(id);
        return ApiResponse.ok("deleted", null);
    }

    @PostMapping(value = "/import-template", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importTemplate(
            @RequestParam("file") MultipartFile file,
            @RequestParam("ruleScope") String ruleScope,
            @RequestParam("eventNature") String eventNature,
            @RequestParam(name = "dept", required = false) String dept,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        String normalizedScope = normalizeScopeRequired(ruleScope);
        String normalizedNature = normalizeNatureRequired(eventNature);
        String normalizedDept = normalizeDept(dept);

        if (login.role == Role.BRANCH_ADMIN) {
            if (!RULE_SCOPE_STAFF.equals(normalizedScope)) {
                throw new AppException(403, "Branch admin can only import STAFF rules");
            }
            normalizedDept = normalizeDept(login.dept);
        }

        List<ExcelUtil.EventRuleTemplateRow> rows = ExcelUtil.readEventRules(file);
        store.clearEventRules(normalizedScope, normalizedNature, normalizedDept);

        int success = 0;
        int skipped = 0;
        int sortNo = 1;
        Set<String> uniqueKeys = new LinkedHashSet<>();
        for (ExcelUtil.EventRuleTemplateRow row : rows) {
            if (row == null || !StringUtils.hasText(row.majorCategory) || !StringUtils.hasText(row.minorCategory)) {
                skipped++;
                continue;
            }
            if (!StringUtils.hasText(row.sceneText) && !StringUtils.hasText(row.indicatorText) && !StringUtils.hasText(row.scoreHint)) {
                skipped++;
                continue;
            }

            String key = String.join("|",
                    row.majorCategory.trim(),
                    row.minorCategory.trim(),
                    row.sceneText == null ? "" : row.sceneText.trim(),
                    row.indicatorText == null ? "" : row.indicatorText.trim(),
                    row.scoreHint == null ? "" : row.scoreHint.trim());
            if (!uniqueKeys.add(key)) {
                skipped++;
                continue;
            }

            EventRuleItem item = new EventRuleItem();
            item.id = null;
            item.ruleScope = normalizedScope;
            item.eventNature = normalizedNature;
            item.dept = normalizedDept;
            item.majorCategory = row.majorCategory.trim();
            item.minorCategory = row.minorCategory.trim();
            item.sceneText = row.sceneText == null ? "" : row.sceneText.trim();
            item.indicatorText = row.indicatorText == null ? "" : row.indicatorText.trim();
            item.scoreHint = row.scoreHint == null ? "" : row.scoreHint.trim();
            item.sort = sortNo++;
            item.enabled = true;
            normalizeForSave(item, login);
            store.saveEventRule(item);
            success++;
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("skipped", skipped);
        return ApiResponse.ok("import completed", result);
    }

    private void normalizeForSave(EventRuleItem item, SessionUser login) {
        if (item == null) {
            throw new AppException(400, "Invalid payload");
        }
        item.ruleScope = normalizeScopeRequired(item.ruleScope);
        item.eventNature = normalizeNatureRequired(item.eventNature);
        item.dept = normalizeDept(item.dept);

        if (login.role == Role.BRANCH_ADMIN) {
            if (!RULE_SCOPE_STAFF.equals(item.ruleScope)) {
                throw new AppException(403, "Branch admin can only manage STAFF rules");
            }
            item.dept = normalizeDept(login.dept);
        }

        item.majorCategory = normalizeRequiredText(item.majorCategory, "majorCategory");
        item.minorCategory = normalizeRequiredText(item.minorCategory, "minorCategory");
        item.sceneText = normalizeOptionalText(item.sceneText, 500);
        item.indicatorText = normalizeOptionalText(item.indicatorText, 500);
        item.scoreHint = normalizeOptionalText(item.scoreHint, 200);
        if (!StringUtils.hasText(item.sceneText) && !StringUtils.hasText(item.indicatorText) && !StringUtils.hasText(item.scoreHint)) {
            throw new AppException(400, "At least one of sceneText, indicatorText, scoreHint is required");
        }
        if (item.sort <= 0) {
            item.sort = 1;
        }
    }

    private int nextSort(String ruleScope, String eventNature, String dept) {
        return store.listEventRules().stream()
                .filter(Objects::nonNull)
                .filter(item -> ruleScope.equals(normalizeScopeOptional(item.ruleScope)))
                .filter(item -> eventNature.equals(normalizeNatureOptional(item.eventNature)))
                .filter(item -> Objects.equals(normalizeDept(item.dept), dept))
                .mapToInt(item -> item.sort)
                .max()
                .orElse(0) + 1;
    }

    private String normalizeRequiredText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw new AppException(400, field + " is required");
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() > 128) {
            normalized = normalized.substring(0, 128);
        }
        return normalized;
    }

    private String normalizeOptionalText(String value, int maxLen) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() > maxLen) {
            normalized = normalized.substring(0, maxLen);
        }
        return normalized;
    }

    private String normalizeDept(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > 128) {
            normalized = normalized.substring(0, 128);
        }
        return normalized;
    }

    private String normalizeScopeRequired(String scope) {
        String normalized = normalizeScopeOptional(scope);
        if (normalized == null) {
            throw new AppException(400, "Invalid ruleScope");
        }
        return normalized;
    }

    private String normalizeScopeOptional(String scope) {
        if (!StringUtils.hasText(scope)) {
            return null;
        }
        String normalized = scope.trim().toUpperCase();
        if (RULE_SCOPE_STAFF.equals(normalized) || RULE_SCOPE_MANAGER.equals(normalized)) {
            return normalized;
        }
        return null;
    }

    private String normalizeNatureRequired(String nature) {
        String normalized = normalizeNatureOptional(nature);
        if (normalized == null) {
            throw new AppException(400, "Invalid eventNature");
        }
        return normalized;
    }

    private String normalizeNatureOptional(String nature) {
        if (!StringUtils.hasText(nature)) {
            return null;
        }
        String normalized = nature.trim().toUpperCase();
        if (EVENT_NATURE_POSITIVE.equals(normalized) || EVENT_NATURE_ALERT.equals(normalized)) {
            return normalized;
        }
        return null;
    }

    private boolean canManageRule(SessionUser login, EventRuleItem item) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN) {
            return RULE_SCOPE_STAFF.equals(normalizeScopeOptional(item.ruleScope))
                    && Objects.equals(normalizeDept(item.dept), normalizeDept(login.dept));
        }
        return false;
    }

    private boolean matchesDeptForUsage(String ruleDept, String targetDept) {
        String normalizedRuleDept = normalizeDept(ruleDept);
        if (!StringUtils.hasText(targetDept)) {
            return normalizedRuleDept == null;
        }
        return normalizedRuleDept == null || normalizedRuleDept.equals(targetDept);
    }

    private Comparator<EventRuleItem> ruleComparator() {
        return Comparator
                .comparing((EventRuleItem item) -> item.ruleScope == null ? "" : item.ruleScope)
                .thenComparing(item -> item.eventNature == null ? "" : item.eventNature)
                .thenComparing(item -> item.dept == null ? "" : item.dept)
                .thenComparing(item -> item.majorCategory == null ? "" : item.majorCategory)
                .thenComparing(item -> item.minorCategory == null ? "" : item.minorCategory)
                .thenComparingInt(item -> item.sort)
                .thenComparing(item -> item.id == null ? Long.MAX_VALUE : item.id);
    }

    private EventRuleItem copyRule(EventRuleItem source) {
        EventRuleItem target = new EventRuleItem();
        target.id = source.id;
        target.ruleScope = source.ruleScope;
        target.eventNature = source.eventNature;
        target.dept = source.dept;
        target.majorCategory = source.majorCategory;
        target.minorCategory = source.minorCategory;
        target.sceneText = source.sceneText;
        target.indicatorText = source.indicatorText;
        target.scoreHint = source.scoreHint;
        target.sort = source.sort;
        target.enabled = source.enabled;
        return target;
    }

    private void assertCanManageOwner(SessionUser login, UserAccount owner) {
        if (login.role == Role.ROOT_ADMIN) {
            if (owner.role == Role.ROOT_ADMIN) {
                throw new AppException(403, "Root admin cannot manage root admin events");
            }
            return;
        }
        if (login.role == Role.BRANCH_ADMIN) {
            if (!Objects.equals(normalizeDept(login.dept), normalizeDept(owner.dept))) {
                throw new AppException(403, "Branch admin can only manage current department");
            }
            if (owner.role != Role.STAFF) {
                throw new AppException(403, "Branch admin can only manage staff");
            }
            return;
        }
        throw new AppException(403, "No permission");
    }
}
