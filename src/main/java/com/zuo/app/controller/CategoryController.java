package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private static final String SCOPE_STAFF = "STAFF";
    private static final String SCOPE_MANAGER = "MANAGER";
    private static final String SCOPE_ALL = "ALL";

    private final InMemoryStore store;
    private final AccessService access;

    public CategoryController(InMemoryStore store, AccessService access) {
        this.store = store;
        this.access = access;
    }

    @GetMapping
    public ApiResponse<List<CategoryItem>> list(HttpSession session) {
        access.requireLogin(session);
        List<CategoryItem> list = store.listCategories();
        list.forEach(item -> item.targetScope = resolveCategoryScope(item));
        return ApiResponse.ok(list);
    }

    @PostMapping
    public ApiResponse<CategoryItem> create(@RequestBody CategoryItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        if (req == null || !StringUtils.hasText(req.name)) {
            throw new AppException(400, "Category name is required");
        }
        String name = req.name.trim();

        req.id = null;
        req.name = name;
        if (req.parentId == null) {
            req.parentId = 0L;
        }
        long normalizedParentId = normalizeParentId(req.parentId);
        if (existsCategoryWithParentAndName(normalizedParentId, name, null)) {
            throw new AppException(400, "Category already exists");
        }
        req.parentId = normalizedParentId;
        validateCategoryPlacement(null, req.parentId);
        String targetScope = normalizeScope(req.targetScope, login, normalizedParentId);
        assertParentScopeCompatible(normalizedParentId, targetScope);
        if (req.sort <= 0) {
            req.sort = store.listCategories().stream()
                    .filter(Objects::nonNull)
                    .mapToInt(item -> item.sort)
                    .max()
                    .orElse(0) + 1;
        }
        CategoryItem saved = store.saveCategory(req);
        store.upsertCategoryScope(saved.id, targetScope);
        saved.targetScope = targetScope;
        return ApiResponse.ok("created", saved);
    }

    @PostMapping(value = "/import-template", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importTemplate(
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "targetScope", required = false) String targetScopeRaw,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);
        String targetScope = normalizeScope(targetScopeRaw, login, 0L);

        List<ExcelUtil.CategoryTemplateRow> rows = ExcelUtil.readCategoryStandards(file);
        int success = 0;
        int skipped = 0;
        List<CategoryItem> existing = store.listCategories();
        Map<String, CategoryItem> byPathKey = new HashMap<>();
        for (CategoryItem item : existing) {
            if (item != null && StringUtils.hasText(item.name)) {
                byPathKey.put(pathKey(item.parentId, item.name), item);
            }
        }
        int nextSort = existing.stream()
                .filter(Objects::nonNull)
                .mapToInt(item -> item.sort)
                .max()
                .orElse(0) + 1;

        String currentL1 = null;
        String currentL2 = null;
        for (ExcelUtil.CategoryTemplateRow row : rows) {
            if (row == null) {
                skipped++;
                continue;
            }

            if (StringUtils.hasText(row.level1)) {
                currentL1 = row.level1.trim();
                currentL2 = null;
            }
            if (!StringUtils.hasText(currentL1)) {
                skipped++;
                continue;
            }

            String l1Key = pathKey(0L, currentL1);
            boolean l1Exists = byPathKey.containsKey(l1Key);
            CategoryItem level1 = ensureImportedCategory(currentL1, 0L, byPathKey, nextSort, targetScope);
            if (level1 == null) {
                skipped++;
                continue;
            }
            if (!l1Exists) {
                success++;
                nextSort++;
            }

            if (StringUtils.hasText(row.level2)) {
                currentL2 = row.level2.trim();
            }
            if (!StringUtils.hasText(currentL2)) {
                continue;
            }

            String l2Key = pathKey(level1.id, currentL2);
            boolean l2Exists = byPathKey.containsKey(l2Key);
            CategoryItem level2 = ensureImportedCategory(currentL2, level1.id, byPathKey, nextSort, targetScope);
            if (level2 == null) {
                skipped++;
                continue;
            }
            if (!l2Exists) {
                success++;
                nextSort++;
            }

            if (!StringUtils.hasText(row.level3)) {
                continue;
            }
            String level3Name = row.level3.trim();
            String l3Key = pathKey(level2.id, level3Name);
            boolean l3Exists = byPathKey.containsKey(l3Key);
            CategoryItem level3 = ensureImportedCategory(level3Name, level2.id, byPathKey, nextSort, targetScope);
            if (level3 == null) {
                skipped++;
                continue;
            }
            if (!l3Exists) {
                success++;
                nextSort++;
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("skipped", skipped);
        return ApiResponse.ok("import completed", result);
    }

    private CategoryItem ensureImportedCategory(
            String name,
            Long parentId,
            Map<String, CategoryItem> byPathKey,
            int sortNo,
            String targetScope
    ) {
        if (!StringUtils.hasText(name)) {
            return null;
        }
        String normalized = name.trim();
        long normalizedParent = normalizeParentId(parentId);
        String key = pathKey(normalizedParent, normalized);
        CategoryItem existed = byPathKey.get(key);
        if (existed != null) {
            String existedScope = resolveCategoryScope(existed);
            String mergedScope = mergeScope(existedScope, targetScope);
            if (mergedScope == null) {
                return null;
            }
            if (!mergedScope.equals(existedScope)) {
                store.upsertCategoryScope(existed.id, mergedScope);
                existed.targetScope = mergedScope;
            }
            return existed;
        }

        validateCategoryPlacement(null, normalizedParent);
        assertParentScopeCompatible(normalizedParent, targetScope);
        CategoryItem item = new CategoryItem();
        item.id = null;
        item.name = normalized;
        item.parentId = normalizedParent;
        item.sort = sortNo;
        item.enabled = true;
        CategoryItem saved = store.saveCategory(item);
        store.upsertCategoryScope(saved.id, targetScope);
        saved.targetScope = targetScope;
        byPathKey.put(key, saved);
        return saved;
    }

    private String mergeScope(String a, String b) {
        String left = normalizeScopeValue(a);
        String right = normalizeScopeValue(b);
        if (left == null || right == null) {
            return null;
        }
        if (left.equals(right)) {
            return left;
        }
        if (SCOPE_ALL.equals(left) || SCOPE_ALL.equals(right)) {
            return SCOPE_ALL;
        }
        if ((SCOPE_STAFF.equals(left) && SCOPE_MANAGER.equals(right))
                || (SCOPE_MANAGER.equals(left) && SCOPE_STAFF.equals(right))) {
            return SCOPE_ALL;
        }
        return null;
    }

    @PutMapping("/{id}")
    public ApiResponse<CategoryItem> update(@PathVariable Long id, @RequestBody CategoryItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        CategoryItem item = store.findCategoryById(id);
        if (item == null) {
            throw new AppException(404, "Category not found");
        }
        long targetParentId = req.parentId == null ? normalizeParentId(item.parentId) : normalizeParentId(req.parentId);
        String targetName = StringUtils.hasText(req.name) ? req.name.trim() : item.name;
        if (!StringUtils.hasText(targetName)) {
            throw new AppException(400, "Category name is required");
        }
        if (existsCategoryWithParentAndName(targetParentId, targetName, id)) {
            throw new AppException(400, "Category already exists");
        }

        if (StringUtils.hasText(req.name)) {
            item.name = targetName;
        }
        validateCategoryPlacement(id, targetParentId);
        item.parentId = normalizeParentId(targetParentId);
        item.enabled = req.enabled;
        if (req.sort > 0) {
            item.sort = req.sort;
        }
        String targetScope = normalizeScope(req.targetScope, login, item.parentId);
        assertParentScopeCompatible(item.parentId, targetScope);
        store.saveCategory(item);
        store.upsertCategoryScope(item.id, targetScope);
        item.targetScope = targetScope;
        return ApiResponse.ok("updated", item);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        if (store.hasChildCategory(id)) {
            throw new AppException(400, "Category has child nodes");
        }

        CategoryItem item = store.findCategoryById(id);
        if (item == null) {
            throw new AppException(404, "Category not found");
        }

        store.deleteCategory(id);
        return ApiResponse.ok("deleted", null);
    }

    private String pathKey(Long parentId, String name) {
        long normalizedParent = normalizeParentId(parentId);
        return normalizedParent + "|" + (name == null ? "" : name.trim());
    }

    private boolean existsCategoryWithParentAndName(Long parentId, String name, Long excludedId) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.isBlank()) {
            return false;
        }
        long normalizedParent = normalizeParentId(parentId);
        return store.listCategories().stream()
                .filter(Objects::nonNull)
                .filter(item -> item.id != null)
                .filter(item -> excludedId == null || !excludedId.equals(item.id))
                .anyMatch(item -> normalizeParentId(item.parentId) == normalizedParent
                        && normalized.equals(item.name == null ? "" : item.name.trim()));
    }

    private String resolveCategoryScope(CategoryItem item) {
        if (item == null || item.id == null) {
            return SCOPE_STAFF;
        }
        String raw = store.getCategoryScope(item.id);
        if (!StringUtils.hasText(raw)) {
            return SCOPE_STAFF;
        }
        try {
            return normalizeScopeValue(raw.trim().toUpperCase());
        } catch (AppException ignore) {
            return SCOPE_STAFF;
        }
    }

    private String normalizeScope(String rawScope, SessionUser login, Long parentId) {
        String scope = StringUtils.hasText(rawScope) ? normalizeScopeValue(rawScope.trim().toUpperCase()) : null;
        long normalizedParent = normalizeParentId(parentId);
        if (scope == null && normalizedParent > 0) {
            CategoryItem parent = store.findCategoryById(normalizedParent);
            if (parent != null) {
                scope = resolveCategoryScope(parent);
            }
        }
        if (scope == null) {
            scope = SCOPE_STAFF;
        }
        if (login.role == Role.BRANCH_ADMIN && !SCOPE_STAFF.equals(scope)) {
            throw new AppException(403, "Branch admin can only manage STAFF category scope");
        }
        return scope;
    }

    private String normalizeScopeValue(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        if (SCOPE_STAFF.equals(value) || SCOPE_MANAGER.equals(value) || SCOPE_ALL.equals(value)) {
            return value;
        }
        throw new AppException(400, "Invalid category scope");
    }

    private void assertParentScopeCompatible(Long parentId, String scope) {
        long normalizedParent = normalizeParentId(parentId);
        if (normalizedParent <= 0) {
            return;
        }
        CategoryItem parent = store.findCategoryById(normalizedParent);
        if (parent == null) {
            throw new AppException(400, "Parent category not found");
        }
        String parentScope = resolveCategoryScope(parent);
        if (!parentScope.equals(scope)) {
            throw new AppException(400, "Category scope must match parent scope");
        }
    }

    private long normalizeParentId(Long parentId) {
        return parentId == null ? 0L : parentId;
    }

    private void validateCategoryPlacement(Long selfId, Long parentId) {
        long normalizedParent = normalizeParentId(parentId);
        if (normalizedParent <= 0) {
            int subtreeHeight = selfId == null ? 1 : getSubtreeHeight(selfId);
            if (subtreeHeight > 3) {
                throw new AppException(400, "Category level exceeds 3");
            }
            return;
        }

        CategoryItem parent = store.findCategoryById(normalizedParent);
        if (parent == null) {
            throw new AppException(400, "Parent category not found");
        }

        if (selfId != null) {
            if (selfId.equals(normalizedParent)) {
                throw new AppException(400, "Category parent cannot be itself");
            }
            if (isDescendant(normalizedParent, selfId)) {
                throw new AppException(400, "Category parent cannot be a child node");
            }
        }

        int parentDepth = getCategoryDepth(normalizedParent);
        if (parentDepth >= 3) {
            throw new AppException(400, "Category supports up to 3 levels");
        }
        int subtreeHeight = selfId == null ? 1 : getSubtreeHeight(selfId);
        if (parentDepth + subtreeHeight > 3) {
            throw new AppException(400, "Category supports up to 3 levels");
        }
    }

    private int getCategoryDepth(Long categoryId) {
        int depth = 0;
        Long cursor = categoryId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && cursor > 0) {
            if (!visited.add(cursor)) {
                throw new AppException(400, "Category tree cycle detected");
            }
            CategoryItem current = store.findCategoryById(cursor);
            if (current == null) {
                throw new AppException(400, "Category parent not found");
            }
            depth++;
            cursor = normalizeParentId(current.parentId);
            if (depth > 20) {
                throw new AppException(400, "Category tree depth is invalid");
            }
        }
        return depth;
    }

    private int getSubtreeHeight(Long rootId) {
        List<CategoryItem> all = store.listCategories();
        Map<Long, List<Long>> children = new HashMap<>();
        for (CategoryItem item : all) {
            if (item == null || item.id == null) {
                continue;
            }
            long parentId = normalizeParentId(item.parentId);
            children.computeIfAbsent(parentId, k -> new ArrayList<>()).add(item.id);
        }
        return computeHeight(rootId, children, new HashSet<>());
    }

    private int computeHeight(Long nodeId, Map<Long, List<Long>> children, Set<Long> visiting) {
        if (nodeId == null || nodeId <= 0) {
            return 0;
        }
        if (!visiting.add(nodeId)) {
            throw new AppException(400, "Category tree cycle detected");
        }
        int max = 1;
        List<Long> childIds = children.getOrDefault(nodeId, List.of());
        for (Long childId : childIds) {
            max = Math.max(max, 1 + computeHeight(childId, children, visiting));
        }
        visiting.remove(nodeId);
        return max;
    }

    private boolean isDescendant(Long nodeId, Long expectedAncestorId) {
        Long cursor = nodeId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && cursor > 0) {
            if (!visited.add(cursor)) {
                break;
            }
            if (cursor.equals(expectedAncestorId)) {
                return true;
            }
            CategoryItem current = store.findCategoryById(cursor);
            if (current == null) {
                break;
            }
            cursor = normalizeParentId(current.parentId);
        }
        return false;
    }

}
