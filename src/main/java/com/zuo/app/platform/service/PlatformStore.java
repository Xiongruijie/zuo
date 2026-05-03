package com.zuo.app.platform.service;

import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.platform.dto.PlatformAccountRoleInput;
import com.zuo.app.platform.dto.PlatformRoleScopeInput;
import com.zuo.app.platform.model.PlatformAccount;
import com.zuo.app.platform.model.PlatformAccountRoleBinding;
import com.zuo.app.platform.model.PlatformAccountView;
import com.zuo.app.platform.model.PlatformOrgUnit;
import com.zuo.app.platform.model.PlatformRole;
import com.zuo.app.platform.model.PlatformRoleAttrDef;
import com.zuo.app.platform.model.PlatformRoleScope;
import com.zuo.app.platform.model.PlatformRoleView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
public class PlatformStore {

    private static final String DEFAULT_DIMENSION = "PARTY";
    private static final String DEFAULT_MODULE_CODE = "ALL";

    private final boolean demoMode;
    private final boolean syncFromLegacyEnabled;
    private final JdbcTemplate jdbc;
    private final JdbcTemplate legacyJdbc;
    private volatile long lastLegacySyncAtMs = 0L;

    private final AtomicLong demoOrgSeq = new AtomicLong(100);
    private final AtomicLong demoRoleSeq = new AtomicLong(200);
    private final AtomicLong demoRoleAttrDefSeq = new AtomicLong(300);
    private final AtomicLong demoRoleScopeSeq = new AtomicLong(400);
    private final AtomicLong demoAccountSeq = new AtomicLong(500);
    private final AtomicLong demoBindingSeq = new AtomicLong(600);

    private final Map<Long, PlatformOrgUnit> demoOrgMap = new ConcurrentHashMap<>();
    private final Map<Long, PlatformRole> demoRoleMap = new ConcurrentHashMap<>();
    private final Map<Long, PlatformRoleAttrDef> demoAttrDefMap = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, String>> demoRoleAttrMap = new ConcurrentHashMap<>();
    private final Map<Long, PlatformRoleScope> demoScopeMap = new ConcurrentHashMap<>();
    private final Map<Long, PlatformAccount> demoAccountMap = new ConcurrentHashMap<>();
    private final Map<Long, PlatformAccountRoleBinding> demoBindingMap = new ConcurrentHashMap<>();

    public PlatformStore(
            @Value("${app.demo-mode:false}") boolean demoMode,
            @Value("${app.platform.sync-from-legacy:false}") boolean syncFromLegacyEnabled,
            @Qualifier("platformJdbcTemplate") JdbcTemplate platformJdbc,
            @Qualifier("legacyJdbcTemplate") JdbcTemplate legacyJdbc
    ) {
        this.demoMode = demoMode;
        this.syncFromLegacyEnabled = syncFromLegacyEnabled;
        this.jdbc = platformJdbc;
        this.legacyJdbc = legacyJdbc;
        if (demoMode) {
            initDemoData();
        } else {
            initRuntimeTables();
            initSeedData();
        }
    }

    public List<PlatformOrgUnit> listOrgUnits() {
        if (demoMode) {
            return demoOrgMap.values().stream()
                    .sorted(Comparator.comparingInt((PlatformOrgUnit item) -> item.level)
                            .thenComparingInt(item -> item.sortNo)
                            .thenComparing(item -> item.id))
                    .map(this::copyOrg)
                    .toList();
        }
        return jdbc.query("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                order by level_no, sort_no, id
                """, orgMapper());
    }

    public synchronized void syncFromLegacyNow() {
        if (demoMode) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastLegacySyncAtMs < 3000) {
            return;
        }
        if (syncFromLegacyEnabled) {
            syncFromLegacyStyleQuant();
        }
        syncPlatformAccountsToLegacy();
        lastLegacySyncAtMs = now;
    }

    public PlatformOrgUnit findOrgById(Long id) {
        if (id == null) {
            return null;
        }
        if (demoMode) {
            PlatformOrgUnit item = demoOrgMap.get(id);
            return item == null ? null : copyOrg(item);
        }
        return queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where id = ?
                """, orgMapper(), id);
    }

    public PlatformOrgUnit saveOrg(PlatformOrgUnit req) {
        validateOrg(req);

        if (demoMode) {
            if (req.id == null) {
                req.id = demoOrgSeq.incrementAndGet();
            }
            PlatformOrgUnit saved = copyOrg(req);
            saved.parentId = saved.parentId == null ? 0L : saved.parentId;
            demoOrgMap.put(saved.id, saved);
            rebuildOrgTreePathsDemo();
            return copyOrg(demoOrgMap.get(saved.id));
        }

        if (req.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into platform_org_unit(code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                bindOrg(ps, req, "/", 1);
                return ps;
            }, keyHolder);
            req.id = keyHolder.getKey().longValue();
        } else {
            jdbc.update("""
                            update platform_org_unit
                            set code = ?, name = ?, dimension = ?, type = ?, parent_id = ?, sort_no = ?, enabled = ?, ext_json = ?
                            where id = ?
                            """,
                    req.code,
                    req.name,
                    req.dimension,
                    req.type,
                    req.parentId == null ? 0L : req.parentId,
                    req.sortNo,
                    req.enabled,
                    req.extJson,
                    req.id
            );
        }

        rebuildOrgTreePathsJdbc();
        return findOrgById(req.id);
    }

    public void deleteOrg(Long orgId) {
        if (orgId == null || orgId <= 0) {
            throw new AppException(400, "orgId is required");
        }
        PlatformOrgUnit org = findOrgById(orgId);
        if (org == null) {
            throw new AppException(404, "org does not exist");
        }

        if (demoMode) {
            boolean hasChildren = demoOrgMap.values().stream()
                    .anyMatch(item -> Objects.equals(item.parentId == null ? 0L : item.parentId, orgId));
            if (hasChildren) {
                throw new AppException(400, "org has child units and cannot be deleted");
            }
            boolean usedByRoleScope = demoScopeMap.values().stream()
                    .anyMatch(item -> item != null && item.orgUnitId != null && Objects.equals(item.orgUnitId, orgId));
            if (usedByRoleScope) {
                throw new AppException(400, "org is referenced by role scopes and cannot be deleted");
            }
            boolean usedByAccountBinding = demoBindingMap.values().stream()
                    .anyMatch(item -> item != null && item.orgUnitId != null && Objects.equals(item.orgUnitId, orgId));
            if (usedByAccountBinding) {
                throw new AppException(400, "org is referenced by account bindings and cannot be deleted");
            }
            demoOrgMap.remove(orgId);
            rebuildOrgTreePathsDemo();
            return;
        }

        Integer childCount = jdbc.queryForObject(
                "select count(1) from platform_org_unit where parent_id = ?",
                Integer.class,
                orgId
        );
        if (childCount != null && childCount > 0) {
            throw new AppException(400, "org has child units and cannot be deleted");
        }
        Integer roleScopeCount = jdbc.queryForObject(
                "select count(1) from platform_role_scope where org_unit_id = ?",
                Integer.class,
                orgId
        );
        if (roleScopeCount != null && roleScopeCount > 0) {
            throw new AppException(400, "org is referenced by role scopes and cannot be deleted");
        }
        Integer bindingCount = jdbc.queryForObject(
                "select count(1) from platform_account_role where org_unit_id = ?",
                Integer.class,
                orgId
        );
        if (bindingCount != null && bindingCount > 0) {
            throw new AppException(400, "org is referenced by account bindings and cannot be deleted");
        }
        jdbc.update("delete from platform_org_unit where id = ?", orgId);
        rebuildOrgTreePathsJdbc();
    }
    public List<PlatformRoleAttrDef> listRoleAttrDefs() {
        if (demoMode) {
            return demoAttrDefMap.values().stream()
                    .sorted(Comparator.comparingInt((PlatformRoleAttrDef item) -> item.sortNo).thenComparing(item -> item.id))
                    .map(this::copyAttrDef)
                    .toList();
        }
        return jdbc.query("""
                select id, attr_key, attr_name, value_type, options_json, sort_no, enabled
                from platform_role_attr_def
                where enabled = 1
                order by sort_no, id
                """, attrDefMapper());
    }

    public List<PlatformRole> listRoles() {
        if (demoMode) {
            return demoRoleMap.values().stream()
                    .sorted(Comparator.comparing((PlatformRole item) -> item.builtin ? 0 : 1).thenComparing(item -> item.id))
                    .map(this::copyRole)
                    .toList();
        }
        return jdbc.query("""
                select id, code, name, description, enabled, builtin
                from platform_role
                order by builtin desc, id
                """, roleMapper());
    }

    public PlatformRole findRoleById(Long roleId) {
        if (roleId == null) {
            return null;
        }
        if (demoMode) {
            PlatformRole role = demoRoleMap.get(roleId);
            return role == null ? null : copyRole(role);
        }
        return queryOne("""
                select id, code, name, description, enabled, builtin
                from platform_role
                where id = ?
                """, roleMapper(), roleId);
    }

    public PlatformRole saveRole(PlatformRole req) {
        validateRole(req);
        if (demoMode) {
            if (req.id == null) {
                req.id = demoRoleSeq.incrementAndGet();
            }
            PlatformRole saved = copyRole(req);
            demoRoleMap.put(saved.id, saved);
            return copyRole(saved);
        }

        if (req.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into platform_role(code, name, description, enabled, builtin)
                        values (?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, req.code);
                ps.setString(2, req.name);
                ps.setString(3, req.description);
                ps.setBoolean(4, req.enabled);
                ps.setBoolean(5, req.builtin);
                return ps;
            }, keyHolder);
            req.id = keyHolder.getKey().longValue();
            return findRoleById(req.id);
        }

        jdbc.update("""
                        update platform_role
                        set code = ?, name = ?, description = ?, enabled = ?
                        where id = ?
                        """,
                req.code,
                req.name,
                req.description,
                req.enabled,
                req.id
        );
        return findRoleById(req.id);
    }

    public void deleteRole(Long roleId) {
        if (roleId == null || roleId <= 0) {
            throw new AppException(400, "roleId is required");
        }
        PlatformRole role = findRoleById(roleId);
        if (role == null) {
            throw new AppException(404, "role does not exist");
        }
        if (role.builtin) {
            throw new AppException(400, "builtin role cannot be deleted");
        }

        if (demoMode) {
            boolean usedByAccount = demoBindingMap.values().stream()
                    .anyMatch(item -> item != null && Objects.equals(item.roleId, roleId));
            if (usedByAccount) {
                throw new AppException(400, "role is bound to accounts and cannot be deleted");
            }
            demoRoleMap.remove(roleId);
            demoRoleAttrMap.remove(roleId);
            demoScopeMap.entrySet().removeIf(entry -> entry.getValue() != null && Objects.equals(entry.getValue().roleId, roleId));
            return;
        }

        Integer bindingCount = jdbc.queryForObject(
                "select count(1) from platform_account_role where role_id = ?",
                Integer.class,
                roleId
        );
        if (bindingCount != null && bindingCount > 0) {
            throw new AppException(400, "role is bound to accounts and cannot be deleted");
        }
        jdbc.update("delete from platform_role_scope where role_id = ?", roleId);
        jdbc.update("delete from platform_role_attr_val where role_id = ?", roleId);
        jdbc.update("delete from platform_role where id = ?", roleId);
    }
    public void replaceRoleAttributes(Long roleId, Map<String, String> attributes) {
        if (roleId == null) {
            throw new AppException(400, "roleId is required");
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        if (attributes != null) {
            for (Map.Entry<String, String> entry : attributes.entrySet()) {
                if (!StringUtils.hasText(entry.getKey())) {
                    continue;
                }
                String key = entry.getKey().trim();
                String value = entry.getValue() == null ? "" : entry.getValue().trim();
                if ("PERSONA_TYPE".equalsIgnoreCase(key)) {
                    String persona = value.toUpperCase();
                    if (!"STAFF".equals(persona) && !"MANAGER".equals(persona)) {
                        throw new AppException(400, "PERSONA_TYPE must be STAFF or MANAGER");
                    }
                    normalized.put("PERSONA_TYPE", persona);
                    continue;
                }
                normalized.put(key, value);
            }
        }

        if (demoMode) {
            demoRoleAttrMap.put(roleId, normalized);
            return;
        }

        jdbc.update("delete from platform_role_attr_val where role_id = ?", roleId);
        for (Map.Entry<String, String> entry : normalized.entrySet()) {
            jdbc.update("""
                            insert into platform_role_attr_val(role_id, attr_key, attr_value)
                            values (?, ?, ?)
                            """, roleId, entry.getKey(), entry.getValue());
        }
    }

    public void replaceRoleScopes(Long roleId, List<PlatformRoleScopeInput> inputs) {
        if (roleId == null) {
            throw new AppException(400, "roleId is required");
        }
        List<PlatformRoleScope> scopes = new ArrayList<>();
        if (inputs != null) {
            for (PlatformRoleScopeInput input : inputs) {
                if (input == null) {
                    continue;
                }
                PlatformRoleScope scope = new PlatformRoleScope();
                scope.roleId = roleId;
                scope.moduleCode = StringUtils.hasText(input.moduleCode) ? input.moduleCode.trim().toUpperCase() : DEFAULT_MODULE_CODE;
                scope.scopeType = StringUtils.hasText(input.scopeType) ? input.scopeType.trim().toUpperCase() : "SELF_AND_DESC";
                scope.orgUnitId = input.orgUnitId;
                scope.enabled = input.enabled == null || input.enabled;
                validateScope(scope);
                scopes.add(scope);
            }
        }

        if (demoMode) {
            demoScopeMap.entrySet().removeIf(item -> roleId.equals(item.getValue().roleId));
            for (PlatformRoleScope scope : scopes) {
                scope.id = demoRoleScopeSeq.incrementAndGet();
                demoScopeMap.put(scope.id, copyScope(scope));
            }
            return;
        }

        jdbc.update("delete from platform_role_scope where role_id = ?", roleId);
        for (PlatformRoleScope scope : scopes) {
            jdbc.update("""
                            insert into platform_role_scope(role_id, module_code, scope_type, org_unit_id, enabled)
                            values (?, ?, ?, ?, ?)
                            """, scope.roleId, scope.moduleCode, scope.scopeType, scope.orgUnitId, scope.enabled);
        }
    }

    public List<PlatformRoleView> listRoleViews() {
        List<PlatformRole> roles = listRoles();
        Map<Long, Map<String, String>> roleAttrs = listRoleAttributesByRole();
        Map<Long, List<PlatformRoleScope>> roleScopes = listRoleScopesByRole();

        List<PlatformRoleView> views = new ArrayList<>();
        for (PlatformRole role : roles) {
            PlatformRoleView view = new PlatformRoleView();
            view.id = role.id;
            view.code = role.code;
            view.name = role.name;
            view.description = role.description;
            view.enabled = role.enabled;
            view.builtin = role.builtin;
            view.attributes.putAll(roleAttrs.getOrDefault(role.id, Map.of()));
            view.scopes.addAll(roleScopes.getOrDefault(role.id, List.of()));
            views.add(view);
        }
        return views;
    }

    public List<PlatformAccount> listAccounts() {
        if (demoMode) {
            return demoAccountMap.values().stream()
                    .sorted(Comparator.comparing((PlatformAccount item) -> item.id))
                    .map(this::copyAccount)
                    .toList();
        }
        return jdbc.query("""
                select id, username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled
                from platform_account
                order by id
                """, accountMapper());
    }

    public PlatformAccount findAccountById(Long accountId) {
        if (accountId == null) {
            return null;
        }
        if (demoMode) {
            PlatformAccount account = demoAccountMap.get(accountId);
            return account == null ? null : copyAccount(account);
        }
        return queryOne("""
                select id, username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled
                from platform_account
                where id = ?
                """, accountMapper(), accountId);
    }

    public PlatformAccount findAccountByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        String normalized = username.trim();
        if (demoMode) {
            return demoAccountMap.values().stream()
                    .filter(item -> item != null && StringUtils.hasText(item.username) && normalized.equalsIgnoreCase(item.username.trim()))
                    .findFirst()
                    .map(this::copyAccount)
                    .orElse(null);
        }
        return queryOne("""
                select id, username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled
                from platform_account
                where upper(username) = upper(?)
                order by case when username = ? then 0 else 1 end, id
                limit 1
                """, accountMapper(), normalized, normalized);
    }

    public void updateAccountPasswordByUsername(String username, String newPassword) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(newPassword)) {
            return;
        }
        String normalizedUsername = username.trim();
        String normalizedPassword = newPassword.trim();
        if (demoMode) {
            for (PlatformAccount account : demoAccountMap.values()) {
                if (account != null && StringUtils.hasText(account.username) && normalizedUsername.equalsIgnoreCase(account.username.trim())) {
                    account.password = normalizedPassword;
                }
            }
            return;
        }
        jdbc.update("update platform_account set password = ? where upper(username) = upper(?)", normalizedPassword, normalizedUsername);
    }

    public Boolean resolveManagerFlagByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        PlatformAccount account = findAccountByUsername(username.trim());
        if (account == null || account.id == null) {
            return null;
        }
        return resolveManagerFlagByAccount(account);
    }

    public boolean canManageManagerQuantByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return false;
        }
        PlatformAccount account = findAccountByUsername(username.trim());
        if (account == null || account.id == null || !account.enabled) {
            return false;
        }
        for (PlatformAccountRoleBinding binding : listAccountBindings(account.id)) {
            if (binding == null || binding.roleId == null) {
                continue;
            }
            PlatformRole role = findRoleById(binding.roleId);
            if (!isManagerPersonaRole(role)) {
                continue;
            }
            List<PlatformRoleScope> scopes = listEnabledScopesByRoleId(binding.roleId);
            for (PlatformRoleScope scope : scopes) {
                if (scope == null || !scope.enabled) {
                    continue;
                }
                String scopeType = StringUtils.hasText(scope.scopeType) ? scope.scopeType.trim().toUpperCase() : "SELF_AND_DESC";
                if ("ALL".equals(scopeType)) {
                    Long bindingOrgId = (binding.orgUnitId != null && binding.orgUnitId > 0) ? binding.orgUnitId : null;
                    if (bindingOrgId == null) {
                        return true;
                    }
                    PlatformOrgUnit bindingOrg = findOrgById(bindingOrgId);
                    if (isTopLevelOrg(bindingOrg)) {
                        return true;
                    }
                    continue;
                }
                Long bindingOrgId = (binding.orgUnitId != null && binding.orgUnitId > 0) ? binding.orgUnitId : null;
                Long scopeOrgId = (scope.orgUnitId != null && scope.orgUnitId > 0) ? scope.orgUnitId : null;
                if (scopeOrgId == null) {
                    continue;
                }
                if (bindingOrgId != null && !scopeCoversOrg(scopeType, scopeOrgId, bindingOrgId)) {
                    continue;
                }
                Long effectiveOrgId = bindingOrgId != null ? bindingOrgId : scopeOrgId;
                PlatformOrgUnit scopeOrg = findOrgById(effectiveOrgId);
                if (isTopLevelOrg(scopeOrg)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean canManageStaffByUsername(String managerUsername, String targetUsername) {
        if (!StringUtils.hasText(managerUsername) || !StringUtils.hasText(targetUsername)) {
            return false;
        }
        String manager = managerUsername.trim();
        String target = targetUsername.trim();
        if (manager.equalsIgnoreCase(target)) {
            return false;
        }

        PlatformAccount managerAccount = findAccountByUsername(manager);
        if (managerAccount == null || managerAccount.id == null) {
            return false;
        }
        PlatformAccount targetAccount = findAccountByUsername(target);
        UserAccountRecord targetLegacyUser = findLegacyUserByUsername(target);
        if (targetAccount == null && targetLegacyUser == null) {
            return false;
        }
        if (!managerAccount.enabled) {
            return false;
        }
        if (targetAccount != null && !targetAccount.enabled) {
            return false;
        }
        if (targetLegacyUser != null && !targetLegacyUser.enabled) {
            return false;
        }

        boolean targetIsManager = (targetAccount != null && Boolean.TRUE.equals(resolveManagerFlagByAccount(targetAccount)))
                || isLegacyManagerRole(targetLegacyUser);
        if (targetIsManager) {
            return false;
        }

        List<PlatformAccountRoleBinding> managerBindings = listAccountBindings(managerAccount.id);
        if (managerBindings.isEmpty()) {
            return false;
        }
        Set<Long> targetOrgIds = resolveTargetOrgIds(targetAccount, targetLegacyUser);
        if (targetOrgIds.isEmpty()) {
            return false;
        }

        for (PlatformAccountRoleBinding binding : managerBindings) {
            if (binding == null || binding.roleId == null) {
                continue;
            }
            if (!isManagerPersonaRole(findRoleById(binding.roleId))) {
                continue;
            }
            List<PlatformRoleScope> scopes = listEnabledScopesByRoleId(binding.roleId);
            if (scopes.isEmpty()) {
                continue;
            }
            for (PlatformRoleScope scope : scopes) {
                if (scope == null || !scope.enabled) {
                    continue;
                }
                String scopeType = StringUtils.hasText(scope.scopeType) ? scope.scopeType.trim().toUpperCase() : "SELF_AND_DESC";
                if ("ALL".equals(scopeType)) {
                    return true;
                }
                Long scopeOrgId = scope.orgUnitId;
                if (scopeOrgId == null || scopeOrgId <= 0) {
                    continue;
                }
                for (Long targetOrgId : targetOrgIds) {
                    if (targetOrgId == null || targetOrgId <= 0) {
                        continue;
                    }
                    if ("SELF_ONLY".equals(scopeType) && scopeOrgId.equals(targetOrgId)) {
                        return true;
                    }
                    if (("SELF_AND_DESC".equals(scopeType) || "CUSTOM".equals(scopeType)) && isOrgDescendantOrSelf(scopeOrgId, targetOrgId)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private Set<Long> resolveTargetOrgIds(PlatformAccount targetAccount, UserAccountRecord targetLegacyUser) {
        Set<Long> targetOrgIds = new HashSet<>();
        if (targetAccount != null && targetAccount.id != null && targetAccount.id > 0) {
            List<PlatformAccountRoleBinding> targetBindings = listAccountBindings(targetAccount.id);
            for (PlatformAccountRoleBinding binding : targetBindings) {
                if (binding == null) {
                    continue;
                }
                if (binding.orgUnitId != null && binding.orgUnitId > 0) {
                    targetOrgIds.add(binding.orgUnitId);
                }
                if (binding.roleId != null && binding.roleId > 0) {
                    List<PlatformRoleScope> scopes = listEnabledScopesByRoleId(binding.roleId);
                    for (PlatformRoleScope scope : scopes) {
                        if (scope != null && scope.enabled && scope.orgUnitId != null && scope.orgUnitId > 0) {
                            targetOrgIds.add(scope.orgUnitId);
                        }
                    }
                }
            }
        }
        if (targetLegacyUser != null) {
            targetOrgIds.addAll(findEnabledOrgIdsByName(targetLegacyUser.deptName));
            targetOrgIds.addAll(findEnabledOrgIdsByName(targetLegacyUser.branchName));
        }
        return targetOrgIds;
    }

    private Set<Long> findEnabledOrgIdsByName(String orgName) {
        if (!StringUtils.hasText(orgName)) {
            return Set.of();
        }
        String normalized = normalizeOrgNameForMatch(orgName);
        if (!StringUtils.hasText(normalized)) {
            return Set.of();
        }
        return listOrgUnits().stream()
                .filter(Objects::nonNull)
                .filter(item -> item.enabled)
                .filter(item -> StringUtils.hasText(item.name))
                .filter(item -> orgNameMatches(normalized, item.name))
                .map(item -> item.id)
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .collect(Collectors.toSet());
    }

    private boolean orgNameMatches(String normalizedTarget, String candidateName) {
        String normalizedCandidate = normalizeOrgNameForMatch(candidateName);
        if (!StringUtils.hasText(normalizedTarget) || !StringUtils.hasText(normalizedCandidate)) {
            return false;
        }
        if (normalizedTarget.equals(normalizedCandidate)) {
            return true;
        }
        return normalizedTarget.contains(normalizedCandidate) || normalizedCandidate.contains(normalizedTarget);
    }

    private String normalizeOrgNameForMatch(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String text = raw.trim().replaceAll("\\s+", "");
        text = text.replace("（", "(").replace("）", ")");
        text = text.replace("(", "").replace(")", "");
        text = text.replace("党总支委员会", "党总支")
                .replace("党总支部", "党总支")
                .replace("党总支", "")
                .replace("党支部委员会", "党支部")
                .replace("党支部", "")
                .replace("支部", "");
        return text.trim();
    }

    private boolean isLegacyManagerRole(UserAccountRecord targetLegacyUser) {
        if (targetLegacyUser == null || !StringUtils.hasText(targetLegacyUser.roleCode)) {
            return false;
        }
        try {
            Role role = Role.valueOf(targetLegacyUser.roleCode.trim().toUpperCase());
            return role == Role.ROOT_ADMIN || role == Role.BRANCH_ADMIN || role == Role.DEPT_LEADER;
        } catch (Exception ignored) {
            return false;
        }
    }

    public PlatformAccount saveAccount(PlatformAccount req) {
        validateAccount(req);
        if (demoMode) {
            if (req.id == null) {
                req.id = demoAccountSeq.incrementAndGet();
            }
            PlatformAccount saved = copyAccount(req);
            if (!StringUtils.hasText(saved.password)) {
                PlatformAccount existing = demoAccountMap.get(saved.id);
                if (existing != null) {
                    saved.password = existing.password;
                }
            }
            if (!StringUtils.hasText(saved.password)) {
                saved.password = "123456";
            }
            demoAccountMap.put(saved.id, saved);
            return copyAccount(saved);
        }

        if (req.id == null) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into platform_account(username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, req.username);
                ps.setString(2, StringUtils.hasText(req.password) ? req.password : "123456");
                ps.setString(3, req.displayName);
                ps.setString(4, req.phone);
                ps.setString(5, req.email);
                ps.setBoolean(6, req.manager);
                ps.setBoolean(7, req.tuanwei);
                ps.setBoolean(8, req.tuangan);
                ps.setBoolean(9, req.enabled);
                return ps;
            }, keyHolder);
            req.id = keyHolder.getKey().longValue();
            return findAccountById(req.id);
        }

        if (StringUtils.hasText(req.password)) {
            jdbc.update("""
                            update platform_account
                            set username = ?, password = ?, display_name = ?, phone = ?, email = ?, is_manager = ?, is_tuanwei = ?, is_tuangan = ?, enabled = ?
                            where id = ?
                            """, req.username, req.password, req.displayName, req.phone, req.email, req.manager, req.tuanwei, req.tuangan, req.enabled, req.id);
        } else {
            jdbc.update("""
                            update platform_account
                            set username = ?, display_name = ?, phone = ?, email = ?, is_manager = ?, is_tuanwei = ?, is_tuangan = ?, enabled = ?
                            where id = ?
                            """, req.username, req.displayName, req.phone, req.email, req.manager, req.tuanwei, req.tuangan, req.enabled, req.id);
        }
        return findAccountById(req.id);
    }

    public void deleteAccount(Long accountId) {
        if (accountId == null || accountId <= 0) {
            throw new AppException(400, "accountId is required");
        }
        PlatformAccount account = findAccountById(accountId);
        if (account == null) {
            throw new AppException(404, "account does not exist");
        }

        if (demoMode) {
            demoBindingMap.entrySet().removeIf(entry -> entry.getValue() != null && Objects.equals(entry.getValue().accountId, accountId));
            demoAccountMap.remove(accountId);
            return;
        }

        jdbc.update("delete from platform_account_role where account_id = ?", accountId);
        jdbc.update("delete from platform_account where id = ?", accountId);
        deleteLegacyUserByUsername(account.username);
    }
    public void replaceAccountRoleBindings(Long accountId, List<PlatformAccountRoleInput> inputs) {
        if (accountId == null) {
            throw new AppException(400, "accountId is required");
        }
        List<PlatformAccountRoleBinding> bindings = new ArrayList<>();
        if (inputs != null) {
            Set<String> unique = new HashSet<>();
            for (PlatformAccountRoleInput input : inputs) {
                if (input == null || input.roleId == null) {
                    continue;
                }
                Long resolvedOrgUnitId = resolveBindingOrgUnitId(input.roleId, input.orgUnitId);
                String key = input.roleId + ":" + resolvedOrgUnitId;
                if (!unique.add(key)) {
                    continue;
                }
                PlatformAccountRoleBinding binding = new PlatformAccountRoleBinding();
                binding.accountId = accountId;
                binding.roleId = input.roleId;
                binding.orgUnitId = resolvedOrgUnitId;
                bindings.add(binding);
            }
        }

        if (demoMode) {
            demoBindingMap.entrySet().removeIf(item -> accountId.equals(item.getValue().accountId));
            for (PlatformAccountRoleBinding binding : bindings) {
                binding.id = demoBindingSeq.incrementAndGet();
                demoBindingMap.put(binding.id, copyBinding(binding));
            }
            syncLegacyStyleQuantUser(accountId);
            return;
        }

        jdbc.update("delete from platform_account_role where account_id = ?", accountId);
        for (PlatformAccountRoleBinding binding : bindings) {
            jdbc.update("""
                            insert into platform_account_role(account_id, role_id, org_unit_id)
                            values (?, ?, ?)
                            """, binding.accountId, binding.roleId, binding.orgUnitId);
        }
        syncLegacyStyleQuantUser(accountId);
    }

    private Long resolveBindingOrgUnitId(Long roleId, Long preferredOrgUnitId) {
        PlatformRole role = findRoleById(roleId);
        if (role == null) {
            throw new AppException(400, "role does not exist");
        }
        if (preferredOrgUnitId != null && preferredOrgUnitId > 0) {
            PlatformOrgUnit org = findOrgById(preferredOrgUnitId);
            if (org == null) {
                throw new AppException(400, "binding orgUnit does not exist");
            }
            return preferredOrgUnitId;
        }
        List<PlatformRoleScope> scopes = listEnabledScopesByRoleId(roleId);
        for (PlatformRoleScope scope : scopes) {
            if (scope.orgUnitId != null && scope.orgUnitId > 0) {
                PlatformOrgUnit org = findOrgById(scope.orgUnitId);
                if (org != null) {
                    return scope.orgUnitId;
                }
            }
        }
        Long rootOrgId = firstRootOrgUnitId();
        if (rootOrgId != null && rootOrgId > 0) {
            return rootOrgId;
        }
        throw new AppException(400, "no available orgUnit for role binding");
    }

    private List<PlatformRoleScope> listEnabledScopesByRoleId(Long roleId) {
        if (roleId == null) {
            return List.of();
        }
        if (demoMode) {
            return demoScopeMap.values().stream()
                    .filter(item -> Objects.equals(item.roleId, roleId) && item.enabled)
                    .sorted(Comparator.comparing(item -> item.id))
                    .map(this::copyScope)
                    .toList();
        }
        return jdbc.query("""
                select id, role_id, module_code, scope_type, org_unit_id, enabled
                from platform_role_scope
                where role_id = ? and enabled = 1
                order by id
                """, scopeMapper(), roleId);
    }

    private List<PlatformAccountRoleBinding> listAccountBindings(Long accountId) {
        if (accountId == null) {
            return List.of();
        }
        if (demoMode) {
            return demoBindingMap.values().stream()
                    .filter(item -> Objects.equals(item.accountId, accountId))
                    .sorted(Comparator.comparing(item -> item.id))
                    .map(this::copyBinding)
                    .toList();
        }
        return jdbc.query("""
                select id, account_id, role_id, org_unit_id
                from platform_account_role
                where account_id = ?
                order by id
                """, bindingMapper(), accountId);
    }

    private void syncLegacyStyleQuantUser(Long accountId) {
        if (demoMode) {
            return;
        }
        if (accountId == null) {
            return;
        }
        PlatformAccount account = findAccountById(accountId);
        if (account == null || !StringUtils.hasText(account.username)) {
            return;
        }

        List<PlatformAccountRoleBinding> bindings = listAccountBindings(accountId);
        PlatformAccountRoleBinding primaryBinding = bindings.isEmpty() ? null : bindings.get(0);

        LegacyUserProfile profile = resolveLegacyUserProfile(account, primaryBinding);
        UserAccountRecord existing = findLegacyUserByUsername(account.username);
        if (existing == null) {
            legacyJdbc.update("""
                    insert into sys_user(username, password, name, role, branch_name, dept_name, enabled)
                    values (?, ?, ?, ?, ?, ?, ?)
                    """,
                    account.username,
                    StringUtils.hasText(account.password) ? account.password : "123456",
                    profile.name,
                    profile.role.name(),
                    profile.branchName,
                    profile.deptName,
                    account.enabled
            );
            return;
        }

        String passwordToSave = StringUtils.hasText(account.password) ? account.password : existing.password;
        if (!StringUtils.hasText(passwordToSave)) {
            passwordToSave = "123456";
        }
        legacyJdbc.update("""
                update sys_user
                set password = ?, name = ?, role = ?, branch_name = ?, dept_name = ?, enabled = ?
                where id = ?
                """,
                passwordToSave,
                profile.name,
                profile.role.name(),
                profile.branchName,
                profile.deptName,
                account.enabled,
                existing.id
        );
    }

    private void syncPlatformAccountsToLegacy() {
        if (demoMode) {
            return;
        }
        List<PlatformAccount> accounts = listAccounts();
        for (PlatformAccount account : accounts) {
            if (account == null || account.id == null) {
                continue;
            }
            syncLegacyStyleQuantUser(account.id);
        }
    }

        private LegacyUserProfile resolveLegacyUserProfile(PlatformAccount account, PlatformAccountRoleBinding binding) {
        LegacyUserProfile profile = new LegacyUserProfile();
        profile.name = StringUtils.hasText(account.displayName) ? account.displayName.trim() : account.username.trim();
        profile.branchName = "未分配组织";
        profile.deptName = "未分配组织";
        profile.role = Role.STAFF;

        PlatformRole role = binding == null ? null : findRoleById(binding.roleId);
        PlatformOrgUnit org = (binding == null || binding.orgUnitId == null || binding.orgUnitId <= 0)
                ? null
                : findOrgById(binding.orgUnitId);

        if (org != null) {
            profile.branchName = resolveBranchName(org);
            profile.deptName = resolveDeptName(org);
        }

        boolean manager = isManagerPersonaRole(role);
        if (role != null && "PLATFORM_ADMIN".equalsIgnoreCase(role.code)) {
            profile.role = Role.ROOT_ADMIN;
            return profile;
        }
        if (manager) {
            if (isTopLevelOrg(org)) {
                profile.role = Role.ROOT_ADMIN;
            } else {
                profile.role = Role.DEPT_LEADER;
            }
            return profile;
        }
        profile.role = Role.STAFF;
        return profile;
    }
    private boolean isManagerPersonaRole(PlatformRole role) {
        if (role == null || role.id == null) {
            return false;
        }
        if (demoMode) {
            Map<String, String> attrs = demoRoleAttrMap.getOrDefault(role.id, Map.of());
            return "MANAGER".equalsIgnoreCase(attrs.getOrDefault("PERSONA_TYPE", ""));
        }
        String value = queryOne("""
                select attr_value
                from platform_role_attr_val
                where role_id = ? and attr_key = 'PERSONA_TYPE'
                """, (rs, rowNum) -> rs.getString("attr_value"), role.id);
        return "MANAGER".equalsIgnoreCase(value);
    }

    private boolean isManagerPersonaAccount(Long accountId) {
        if (accountId == null || accountId <= 0) {
            return false;
        }
        List<PlatformAccountRoleBinding> bindings = listAccountBindings(accountId);
        for (PlatformAccountRoleBinding binding : bindings) {
            if (binding == null || binding.roleId == null) {
                continue;
            }
            if (isManagerPersonaRole(findRoleById(binding.roleId))) {
                return true;
            }
        }
        return false;
    }

    private Boolean resolveManagerFlagByAccount(PlatformAccount account) {
        if (account == null || account.id == null || account.id <= 0) {
            return null;
        }
        if (account.manager) {
            return true;
        }
        return isManagerPersonaAccount(account.id);
    }

    private boolean isOrgDescendantOrSelf(Long ancestorOrgId, Long targetOrgId) {
        if (ancestorOrgId == null || targetOrgId == null || ancestorOrgId <= 0 || targetOrgId <= 0) {
            return false;
        }
        if (ancestorOrgId.equals(targetOrgId)) {
            return true;
        }
        PlatformOrgUnit target = findOrgById(targetOrgId);
        if (target == null || !StringUtils.hasText(target.path)) {
            return false;
        }
        String path = target.path;
        String marker = "/" + ancestorOrgId + "/";
        return path.contains(marker);
    }

    private boolean scopeCoversOrg(String scopeTypeRaw, Long scopeOrgId, Long targetOrgId) {
        if (scopeOrgId == null || scopeOrgId <= 0 || targetOrgId == null || targetOrgId <= 0) {
            return false;
        }
        String scopeType = StringUtils.hasText(scopeTypeRaw) ? scopeTypeRaw.trim().toUpperCase() : "SELF_AND_DESC";
        if ("SELF_ONLY".equals(scopeType)) {
            return scopeOrgId.equals(targetOrgId);
        }
        if ("ALL".equals(scopeType)) {
            return true;
        }
        return isOrgDescendantOrSelf(scopeOrgId, targetOrgId);
    }

    private boolean isTopLevelOrg(PlatformOrgUnit org) {
        if (org == null || !org.enabled) {
            return false;
        }
        Long parentId = org.parentId == null ? 0L : org.parentId;
        return parentId <= 0;
    }

        private String resolveBranchName(PlatformOrgUnit org) {
        PlatformOrgUnit cursor = org;
        PlatformOrgUnit fallback = org;
        int guard = 0;
        while (cursor != null && guard++ < 20) {
            if ("GENERAL_BRANCH".equalsIgnoreCase(cursor.type) || "BRANCH".equalsIgnoreCase(cursor.type)) {
                return cursor.name;
            }
            fallback = cursor;
            if (cursor.parentId == null || cursor.parentId <= 0) {
                break;
            }
            cursor = findOrgById(cursor.parentId);
        }
        return fallback != null && StringUtils.hasText(fallback.name) ? fallback.name : "未分配组织";
    }

    private String resolveDeptName(PlatformOrgUnit org) {
        PlatformOrgUnit cursor = org;
        PlatformOrgUnit fallback = org;
        int guard = 0;
        while (cursor != null && guard++ < 20) {
            if ("DEPT".equalsIgnoreCase(cursor.type)) {
                return cursor.name;
            }
            fallback = cursor;
            if (cursor.parentId == null || cursor.parentId <= 0) {
                break;
            }
            cursor = findOrgById(cursor.parentId);
        }
        return fallback != null && StringUtils.hasText(fallback.name) ? fallback.name : "未分配组织";
    }
    private UserAccountRecord findLegacyUserByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        String normalized = username.trim();
        try {
            return legacyJdbc.queryForObject("""
                    select id, username, password, name, role, branch_name, dept_name, enabled
                    from sys_user
                    where upper(username) = upper(?)
                    order by case when username = ? then 0 else 1 end, id
                    limit 1
                    """, (rs, rowNum) -> {
                UserAccountRecord item = new UserAccountRecord();
                item.id = rs.getLong("id");
                item.username = rs.getString("username");
                item.password = rs.getString("password");
                item.roleCode = rs.getString("role");
                item.branchName = rs.getString("branch_name");
                item.deptName = rs.getString("dept_name");
                item.enabled = rs.getBoolean("enabled");
                return item;
            }, normalized, normalized);
        } catch (Exception ignore) {
            return null;
        }
    }

    private void deleteLegacyUserByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        legacyJdbc.update("delete from sys_user where upper(username) = upper(?)", username.trim());
    }

    private Long firstRootOrgUnitId() {
        if (demoMode) {
            return demoOrgMap.values().stream()
                    .filter(item -> item.parentId != null && item.parentId == 0L)
                    .sorted(Comparator.comparingInt((PlatformOrgUnit item) -> item.sortNo).thenComparing(item -> item.id))
                    .map(item -> item.id)
                    .findFirst()
                    .orElse(null);
        }
        PlatformOrgUnit root = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where parent_id = 0
                order by sort_no, id
                limit 1
                """, orgMapper());
        return root == null ? null : root.id;
    }

    public List<PlatformAccountView> listAccountViews() {
        List<PlatformAccount> accounts = listAccounts();
        Map<Long, List<PlatformAccountRoleBinding>> roleMap = listBindingsByAccount();

        List<PlatformAccountView> views = new ArrayList<>();
        for (PlatformAccount account : accounts) {
            PlatformAccountView view = new PlatformAccountView();
            view.id = account.id;
            view.username = account.username;
            view.displayName = account.displayName;
            view.phone = account.phone;
            view.email = account.email;
            view.manager = account.manager;
            view.tuanwei = account.tuanwei;
            view.tuangan = account.tuangan;
            view.enabled = account.enabled;
            view.roleBindings.addAll(roleMap.getOrDefault(account.id, List.of()));
            views.add(view);
        }
        return views;
    }

    private void initRuntimeTables() {
        jdbc.execute("""
                create table if not exists platform_org_unit (
                  id bigint not null auto_increment,
                  code varchar(64) not null,
                  name varchar(128) not null,
                  dimension varchar(32) not null,
                  type varchar(32) not null,
                  parent_id bigint not null default 0,
                  path varchar(512) not null,
                  level_no int not null default 1,
                  sort_no int not null default 1,
                  enabled tinyint(1) not null default 1,
                  ext_json varchar(1000) null,
                  created_at datetime not null default current_timestamp,
                  updated_at datetime not null default current_timestamp on update current_timestamp,
                  primary key (id),
                  unique key uk_platform_org_code (code),
                  key idx_platform_org_parent (parent_id),
                  key idx_platform_org_path (path)
                ) engine=InnoDB default charset=utf8mb4
                """);

        jdbc.execute("""
                create table if not exists platform_role (
                  id bigint not null auto_increment,
                  code varchar(64) not null,
                  name varchar(128) not null,
                  description varchar(500) null,
                  enabled tinyint(1) not null default 1,
                  builtin tinyint(1) not null default 0,
                  created_at datetime not null default current_timestamp,
                  updated_at datetime not null default current_timestamp on update current_timestamp,
                  primary key (id),
                  unique key uk_platform_role_code (code)
                ) engine=InnoDB default charset=utf8mb4
                """);

        jdbc.execute("""
                create table if not exists platform_role_attr_def (
                  id bigint not null auto_increment,
                  attr_key varchar(64) not null,
                  attr_name varchar(128) not null,
                  value_type varchar(32) not null,
                  options_json varchar(1000) null,
                  sort_no int not null default 1,
                  enabled tinyint(1) not null default 1,
                  primary key (id),
                  unique key uk_platform_role_attr_key (attr_key)
                ) engine=InnoDB default charset=utf8mb4
                """);

        jdbc.execute("""
                create table if not exists platform_role_attr_val (
                  role_id bigint not null,
                  attr_key varchar(64) not null,
                  attr_value varchar(500) not null,
                  primary key (role_id, attr_key),
                  key idx_platform_role_attr_key (attr_key)
                ) engine=InnoDB default charset=utf8mb4
                """);

        jdbc.execute("""
                create table if not exists platform_role_scope (
                  id bigint not null auto_increment,
                  role_id bigint not null,
                  module_code varchar(64) not null,
                  scope_type varchar(32) not null,
                  org_unit_id bigint null,
                  enabled tinyint(1) not null default 1,
                  created_at datetime not null default current_timestamp,
                  updated_at datetime not null default current_timestamp on update current_timestamp,
                  primary key (id),
                  key idx_platform_role_scope_role (role_id),
                  key idx_platform_role_scope_org (org_unit_id)
                ) engine=InnoDB default charset=utf8mb4
                """);

        jdbc.execute("""
                create table if not exists platform_account (
                  id bigint not null auto_increment,
                  username varchar(64) not null,
                  password varchar(128) not null,
                  display_name varchar(128) not null,
                  phone varchar(64) null,
                  email varchar(128) null,
                  is_manager tinyint(1) not null default 0,
                  is_tuanwei tinyint(1) not null default 0,
                  is_tuangan tinyint(1) not null default 0,
                  enabled tinyint(1) not null default 1,
                  created_at datetime not null default current_timestamp,
                  updated_at datetime not null default current_timestamp on update current_timestamp,
                  primary key (id),
                  unique key uk_platform_account_username (username)
                ) engine=InnoDB default charset=utf8mb4
                """);
        ensureAccountColumns();

        jdbc.execute("""
                create table if not exists platform_account_role (
                  id bigint not null auto_increment,
                  account_id bigint not null,
                  role_id bigint not null,
                  org_unit_id bigint not null,
                  created_at datetime not null default current_timestamp,
                  primary key (id),
                  unique key uk_platform_account_role (account_id, role_id, org_unit_id),
                  key idx_platform_account_role_account (account_id),
                  key idx_platform_account_role_role (role_id),
                  key idx_platform_account_role_org (org_unit_id)
                ) engine=InnoDB default charset=utf8mb4
                """);
    }

    private void initSeedData() {
        seedRoleAttrDef("PERSONA_TYPE", "角色类型", "ENUM", "[\"STAFF\",\"MANAGER\"]", 1);
        seedRoleAttrDef("IS_ADMIN", "是否管理员", "BOOLEAN", "[\"true\",\"false\"]", 2);
        seedRoleAttrDef("IS_TUANWEI", "是否团委", "BOOLEAN", "[\"true\",\"false\"]", 3);
        seedRoleAttrDef("IS_TUANWEI_ADMIN", "是否团干", "BOOLEAN", "[\"true\",\"false\"]", 4);
        if (!syncFromLegacyEnabled) {
            cleanupLegacyGeneratedOrgs();
        }
        ensureBaselineOrgStructure();

        Integer orgCount = jdbc.queryForObject("select count(1) from platform_org_unit", Integer.class);
        Integer roleCount = jdbc.queryForObject("select count(1) from platform_role", Integer.class);
        Integer accountCount = jdbc.queryForObject("select count(1) from platform_account", Integer.class);
        boolean bootstrapEmpty = (orgCount == null || orgCount == 0)
                && (roleCount == null || roleCount == 0)
                && (accountCount == null || accountCount == 0);
        if (!bootstrapEmpty) {
            if (syncFromLegacyEnabled) {
                syncFromLegacyStyleQuant();
            } else {
                syncPlatformAccountsToLegacy();
            }
            return;
        }

        PlatformOrgUnit root = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where code = 'PARTY_GB_JSBZ'
                limit 1
                """, orgMapper());
        if (root == null) {
            throw new AppException(500, "baseline root org missing");
        }
        PlatformOrgUnit run = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where code = 'PARTY_BRANCH_RUN'
                limit 1
                """, orgMapper());
        PlatformOrgUnit maintain = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where code = 'PARTY_BRANCH_MAINT'
                limit 1
                """, orgMapper());

        PlatformRole platformAdmin = seedRole("PLATFORM_ADMIN", "平台管理员", "平台全局管理角色", true, true);
        PlatformRole generalSecretary = seedRole("PARTY_GENERAL_SECRETARY", "党总支书记", "管理党总支范围业务", true, false);
        PlatformRole branchSecretary = seedRole("PARTY_BRANCH_SECRETARY", "党支部书记", "管理本党支部范围业务", true, false);
        PlatformRole staffRole = seedRole("PLATFORM_STAFF", "职员", "普通职员角色", true, false);

        seedRoleAttrValue(platformAdmin.id, Map.of(
                "PERSONA_TYPE", "MANAGER",
                "IS_ADMIN", "true",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        ));
        seedRoleAttrValue(generalSecretary.id, Map.of(
                "PERSONA_TYPE", "MANAGER",
                "IS_ADMIN", "false",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        ));
        seedRoleAttrValue(branchSecretary.id, Map.of(
                "PERSONA_TYPE", "MANAGER",
                "IS_ADMIN", "false",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        ));
        seedRoleAttrValue(staffRole.id, Map.of(
                "PERSONA_TYPE", "STAFF",
                "IS_ADMIN", "false",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        ));

        seedRoleScope(platformAdmin.id, "ALL", "ALL", null);
        seedRoleScope(generalSecretary.id, "ALL", "SELF_AND_DESC", root.id);
        if (run != null) {
            seedRoleScope(branchSecretary.id, "ALL", "SELF_AND_DESC", run.id);
        }
        if (maintain != null) {
            seedRoleScope(branchSecretary.id, "ALL", "SELF_AND_DESC", maintain.id);
        }
        seedRoleScope(staffRole.id, "ALL", "SELF_ONLY", root.id);

        PlatformAccount admin = seedAccount("platform_admin", "123456", "平台管理员");
        seedBinding(admin.id, platformAdmin.id, root.id);

        if (syncFromLegacyEnabled) {
            syncFromLegacyStyleQuant();
        } else {
            syncPlatformAccountsToLegacy();
        }
    }

    private void initDemoData() {
        seedRoleAttrDefDemo("PERSONA_TYPE", "角色类型", "ENUM", "[\"STAFF\",\"MANAGER\"]", 1);
        seedRoleAttrDefDemo("IS_ADMIN", "是否管理员", "BOOLEAN", "[\"true\",\"false\"]", 2);
        seedRoleAttrDefDemo("IS_TUANWEI", "是否团委", "BOOLEAN", "[\"true\",\"false\"]", 3);
        seedRoleAttrDefDemo("IS_TUANWEI_ADMIN", "是否团干", "BOOLEAN", "[\"true\",\"false\"]", 4);
        PlatformOrgUnit root = ensureBaselineOrgStructureDemo();

        PlatformRole platformAdmin = seedRoleDemo("PLATFORM_ADMIN", "平台管理员", "平台全局管理角色", true, true);
        PlatformRole generalSecretary = seedRoleDemo("PARTY_GENERAL_SECRETARY", "党总支书记", "管理党总支范围业务", true, false);

        demoRoleAttrMap.put(platformAdmin.id, new LinkedHashMap<>(Map.of(
                "PERSONA_TYPE", "MANAGER",
                "IS_ADMIN", "true",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        )));
        demoRoleAttrMap.put(generalSecretary.id, new LinkedHashMap<>(Map.of(
                "PERSONA_TYPE", "MANAGER",
                "IS_ADMIN", "false",
                "IS_TUANWEI", "false",
                "IS_TUANWEI_ADMIN", "false"
        )));

        PlatformRoleScope adminScope = new PlatformRoleScope();
        adminScope.id = demoRoleScopeSeq.incrementAndGet();
        adminScope.roleId = platformAdmin.id;
        adminScope.moduleCode = "ALL";
        adminScope.scopeType = "ALL";
        adminScope.enabled = true;
        demoScopeMap.put(adminScope.id, adminScope);

        PlatformRoleScope secretaryScope = new PlatformRoleScope();
        secretaryScope.id = demoRoleScopeSeq.incrementAndGet();
        secretaryScope.roleId = generalSecretary.id;
        secretaryScope.moduleCode = "ALL";
        secretaryScope.scopeType = "SELF_AND_DESC";
        secretaryScope.orgUnitId = root.id;
        secretaryScope.enabled = true;
        demoScopeMap.put(secretaryScope.id, secretaryScope);

        PlatformAccount account = new PlatformAccount();
        account.id = demoAccountSeq.incrementAndGet();
        account.username = "platform_admin";
        account.password = "123456";
        account.displayName = "平台管理员";
        account.phone = "";
        account.email = "";
        account.enabled = true;
        demoAccountMap.put(account.id, account);

        PlatformAccountRoleBinding binding = new PlatformAccountRoleBinding();
        binding.id = demoBindingSeq.incrementAndGet();
        binding.accountId = account.id;
        binding.roleId = platformAdmin.id;
        binding.orgUnitId = root.id;
        demoBindingMap.put(binding.id, binding);
    }

    private PlatformOrgUnit seedOrg(String code, String name, String dimension, String type, Long parentId, int sortNo) {
        PlatformOrgUnit existing = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where code = ?
                """, orgMapper(), code);
        if (existing != null) {
            boolean changed = !Objects.equals(existing.name, name)
                    || !Objects.equals(existing.dimension, dimension)
                    || !Objects.equals(existing.type, type)
                    || !Objects.equals(existing.parentId == null ? 0L : existing.parentId, parentId == null ? 0L : parentId)
                    || existing.sortNo != sortNo
                    || !existing.enabled;
            if (!changed) {
                return existing;
            }
            existing.name = name;
            existing.dimension = dimension;
            existing.type = type;
            existing.parentId = parentId == null ? 0L : parentId;
            existing.sortNo = sortNo;
            existing.enabled = true;
            return saveOrg(existing);
        }
        PlatformOrgUnit item = new PlatformOrgUnit();
        item.code = code;
        item.name = name;
        item.dimension = dimension;
        item.type = type;
        item.parentId = parentId;
        item.sortNo = sortNo;
        item.path = "/";
        item.level = 1;
        item.enabled = true;
        item.extJson = "";
        return saveOrg(item);
    }

    private PlatformOrgUnit seedOrgDemo(String code, String name, String dimension, String type, Long parentId, int sortNo) {
        for (PlatformOrgUnit item : demoOrgMap.values()) {
            if (code.equals(item.code)) {
                return item;
            }
        }
        PlatformOrgUnit item = new PlatformOrgUnit();
        item.id = demoOrgSeq.incrementAndGet();
        item.code = code;
        item.name = name;
        item.dimension = dimension;
        item.type = type;
        item.parentId = parentId;
        item.sortNo = sortNo;
        item.enabled = true;
        item.extJson = "";
        demoOrgMap.put(item.id, item);
        return item;
    }

    private void ensureBaselineOrgStructure() {
        PlatformOrgUnit root = seedOrg("PARTY_GB_JSBZ", "技术保障部党总支", DEFAULT_DIMENSION, "GENERAL_BRANCH", 0L, 1);
        seedOrg("PARTY_BRANCH_RUN", "运行保障室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 1);
        seedOrg("PARTY_BRANCH_MAINT", "装备维护室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 2);
        PlatformOrgUnit tech = seedOrg("PARTY_BRANCH_TECH", "技术综合室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 3);
        seedOrg("DEPT_TECH_BIZ", "技术业务室党支部", "ADMIN", "DEPT", tech.id, 1);
        seedOrg("DEPT_OFFICE", "综合办公室党支部", "ADMIN", "DEPT", tech.id, 2);
        seedOrg("DEPT_DATA", "数据服务室党支部", "ADMIN", "DEPT", tech.id, 3);
        rebuildOrgTreePathsJdbc();
    }

    private PlatformOrgUnit ensureBaselineOrgStructureDemo() {
        PlatformOrgUnit root = seedOrgDemo("PARTY_GB_JSBZ", "技术保障部党总支", DEFAULT_DIMENSION, "GENERAL_BRANCH", 0L, 1);
        seedOrgDemo("PARTY_BRANCH_RUN", "运行保障室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 1);
        seedOrgDemo("PARTY_BRANCH_MAINT", "装备维护室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 2);
        PlatformOrgUnit tech = seedOrgDemo("PARTY_BRANCH_TECH", "技术综合室党支部", DEFAULT_DIMENSION, "BRANCH", root.id, 3);
        seedOrgDemo("DEPT_TECH_BIZ", "技术业务室党支部", "ADMIN", "DEPT", tech.id, 1);
        seedOrgDemo("DEPT_OFFICE", "综合办公室党支部", "ADMIN", "DEPT", tech.id, 2);
        seedOrgDemo("DEPT_DATA", "数据服务室党支部", "ADMIN", "DEPT", tech.id, 3);
        rebuildOrgTreePathsDemo();
        return root;
    }

    private void cleanupLegacyGeneratedOrgs() {
        boolean changed = true;
        while (changed) {
            changed = false;
            List<Long> legacyOrgIds = jdbc.query("""
                    select id
                    from platform_org_unit
                    where code like 'LEGACY_BRANCH_%' or code like 'LEGACY_DEPT_%'
                    order by id desc
                    """, (rs, rowNum) -> rs.getLong("id"));
            for (Long orgId : legacyOrgIds) {
                Integer childCount = jdbc.queryForObject("select count(1) from platform_org_unit where parent_id = ?", Integer.class, orgId);
                if (childCount != null && childCount > 0) {
                    continue;
                }
                Integer scopeRef = jdbc.queryForObject("select count(1) from platform_role_scope where org_unit_id = ?", Integer.class, orgId);
                if (scopeRef != null && scopeRef > 0) {
                    continue;
                }
                Integer bindingRef = jdbc.queryForObject("select count(1) from platform_account_role where org_unit_id = ?", Integer.class, orgId);
                if (bindingRef != null && bindingRef > 0) {
                    continue;
                }
                jdbc.update("delete from platform_org_unit where id = ?", orgId);
                changed = true;
            }
        }
    }

    private PlatformRole seedRole(String code, String name, String description, boolean enabled, boolean builtin) {
        PlatformRole existing = queryOne("""
                select id, code, name, description, enabled, builtin
                from platform_role
                where code = ?
                """, roleMapper(), code);
        if (existing != null) {
            boolean changed = !Objects.equals(existing.name, name)
                    || !Objects.equals(existing.description, description)
                    || existing.enabled != enabled
                    || existing.builtin != builtin;
            if (changed) {
                existing.name = name;
                existing.description = description;
                existing.enabled = enabled;
                existing.builtin = builtin;
                return saveRole(existing);
            }
            return existing;
        }
        PlatformRole role = new PlatformRole();
        role.code = code;
        role.name = name;
        role.description = description;
        role.enabled = enabled;
        role.builtin = builtin;
        return saveRole(role);
    }

    private PlatformRole seedRoleDemo(String code, String name, String description, boolean enabled, boolean builtin) {
        for (PlatformRole item : demoRoleMap.values()) {
            if (code.equals(item.code)) {
                return item;
            }
        }
        PlatformRole role = new PlatformRole();
        role.id = demoRoleSeq.incrementAndGet();
        role.code = code;
        role.name = name;
        role.description = description;
        role.enabled = enabled;
        role.builtin = builtin;
        demoRoleMap.put(role.id, role);
        return role;
    }

    private PlatformAccount seedAccount(String username, String password, String displayName) {
        PlatformAccount existing = queryOne("""
                select id, username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled
                from platform_account
                where username = ?
                """, accountMapper(), username);
        if (existing != null) {
            boolean changed = false;
            if (StringUtils.hasText(displayName) && !Objects.equals(existing.displayName, displayName)) {
                existing.displayName = displayName;
                changed = true;
            }
            if (!existing.enabled) {
                existing.enabled = true;
                changed = true;
            }
            if (changed) {
                saveAccount(existing);
            }
            return existing;
        }
        PlatformAccount item = new PlatformAccount();
        item.username = username;
        item.password = password;
        item.displayName = displayName;
        item.phone = "";
        item.email = "";
        item.enabled = true;
        return saveAccount(item);
    }

    private void seedBinding(Long accountId, Long roleId, Long orgUnitId) {
        Integer count = jdbc.queryForObject("""
                select count(1) from platform_account_role where account_id = ? and role_id = ? and org_unit_id = ?
                """, Integer.class, accountId, roleId, orgUnitId);
        if (count == null || count <= 0) {
            jdbc.update("insert into platform_account_role(account_id, role_id, org_unit_id) values (?, ?, ?)", accountId, roleId, orgUnitId);
        }
    }

    private void seedRoleScope(Long roleId, String moduleCode, String scopeType, Long orgUnitId) {
        Integer count = jdbc.queryForObject("""
                select count(1)
                from platform_role_scope
                where role_id = ? and module_code = ? and scope_type = ? and ((org_unit_id is null and ? is null) or org_unit_id = ?)
                """, Integer.class, roleId, moduleCode, scopeType, orgUnitId, orgUnitId);
        if (count == null || count <= 0) {
            jdbc.update("""
                    insert into platform_role_scope(role_id, module_code, scope_type, org_unit_id, enabled)
                    values (?, ?, ?, ?, 1)
                    """, roleId, moduleCode, scopeType, orgUnitId);
        }
    }

    private void seedRoleAttrDef(String attrKey, String attrName, String valueType, String optionsJson, int sortNo) {
        Integer count = jdbc.queryForObject("select count(1) from platform_role_attr_def where attr_key = ?", Integer.class, attrKey);
        if (count == null || count <= 0) {
            jdbc.update("""
                    insert into platform_role_attr_def(attr_key, attr_name, value_type, options_json, sort_no, enabled)
                    values (?, ?, ?, ?, ?, 1)
                    """, attrKey, attrName, valueType, optionsJson, sortNo);
            return;
        }
        jdbc.update("""
                update platform_role_attr_def
                set attr_name = ?, value_type = ?, options_json = ?, sort_no = ?, enabled = 1
                where attr_key = ?
                """, attrName, valueType, optionsJson, sortNo, attrKey);
    }

    private void seedRoleAttrDefDemo(String attrKey, String attrName, String valueType, String optionsJson, int sortNo) {
        boolean exists = demoAttrDefMap.values().stream().anyMatch(item -> attrKey.equals(item.attrKey));
        if (exists) {
            return;
        }
        PlatformRoleAttrDef item = new PlatformRoleAttrDef();
        item.id = demoRoleAttrDefSeq.incrementAndGet();
        item.attrKey = attrKey;
        item.attrName = attrName;
        item.valueType = valueType;
        item.optionsJson = optionsJson;
        item.sortNo = sortNo;
        item.enabled = true;
        demoAttrDefMap.put(item.id, item);
    }

    private void seedRoleAttrValue(Long roleId, Map<String, String> values) {
        for (Map.Entry<String, String> entry : values.entrySet()) {
            Integer count = jdbc.queryForObject("""
                    select count(1) from platform_role_attr_val where role_id = ? and attr_key = ?
                    """, Integer.class, roleId, entry.getKey());
            if (count == null || count <= 0) {
                jdbc.update("""
                        insert into platform_role_attr_val(role_id, attr_key, attr_value)
                        values (?, ?, ?)
                        """, roleId, entry.getKey(), entry.getValue());
            }
        }
    }

    private void syncFromLegacyStyleQuant() {
        cleanupLegacyStyleQuantArtifacts();
        List<LegacyUser> legacyUsers = listLegacyUsers();
        if (legacyUsers.isEmpty()) {
            return;
        }

        Long fallbackRootOrgId = findAnyRootOrgId();

        Map<String, Long> branchOrgIdMap = new HashMap<>();
        Map<String, Long> deptOrgIdMap = new HashMap<>();
        int branchSort = 100;
        int deptSort = 100;

        for (LegacyUser legacy : legacyUsers) {
            String branchName = cleanText(legacy.branchName);
            Long branchOrgId = null;
            if (StringUtils.hasText(branchName)) {
                branchOrgId = branchOrgIdMap.get(branchName);
                if (branchOrgId == null) {
                    PlatformOrgUnit branch = ensureOrgByName("LEGACY_BRANCH", branchName, "ADMIN", "GENERAL_BRANCH", 0L, branchSort++);
                    branchOrgId = branch.id;
                    branchOrgIdMap.put(branchName, branchOrgId);
                }
            }

            String deptName = cleanText(legacy.deptName);
            Long deptOrgId = null;
            if (StringUtils.hasText(deptName)) {
                Long parentId = branchOrgId == null ? 0L : branchOrgId;
                String deptKey = parentId + "|" + deptName;
                deptOrgId = deptOrgIdMap.get(deptKey);
                if (deptOrgId == null) {
                    PlatformOrgUnit dept = ensureOrgByName("LEGACY_DEPT", deptName, "ADMIN", "DEPT", parentId, deptSort++);
                    deptOrgId = dept.id;
                    deptOrgIdMap.put(deptKey, deptOrgId);
                }
            }

            upsertAccountFromLegacy(legacy);
        }

        rebuildOrgTreePathsJdbc();
    }

    private void cleanupLegacyStyleQuantArtifacts() {
        jdbc.update("""
                update platform_role_scope
                set module_code = 'ALL'
                where module_code = 'STYLE_QUANT'
                """);

        List<Long> legacyRoleIds = jdbc.query("""
                select id
                from platform_role
                where code in ('LEGACY_ROOT_ADMIN', 'LEGACY_BRANCH_ADMIN', 'LEGACY_DEPT_LEADER', 'LEGACY_STAFF')
                """, (rs, rowNum) -> rs.getLong("id"));
        if (legacyRoleIds.isEmpty()) {
            return;
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(legacyRoleIds.size(), "?"));
        Object[] args = legacyRoleIds.toArray(new Object[0]);

        jdbc.update("delete from platform_account_role where role_id in (" + placeholders + ")", args);
        jdbc.update("delete from platform_role_scope where role_id in (" + placeholders + ")", args);
        jdbc.update("delete from platform_role_attr_val where role_id in (" + placeholders + ")", args);
        jdbc.update("delete from platform_role where id in (" + placeholders + ")", args);
    }

    private List<LegacyUser> listLegacyUsers() {
        try {
            return legacyJdbc.query("""
                    select id, username, password, name, role, branch_name, dept_name, enabled
                    from sys_user
                    order by id
                    """, (rs, rowNum) -> {
                LegacyUser user = new LegacyUser();
                user.id = rs.getLong("id");
                user.username = rs.getString("username");
                user.password = rs.getString("password");
                user.name = rs.getString("name");
                user.roleCode = rs.getString("role");
                user.branchName = rs.getString("branch_name");
                user.deptName = rs.getString("dept_name");
                user.enabled = rs.getBoolean("enabled");
                return user;
            });
        } catch (Exception ignore) {
            return List.of();
        }
    }

    private PlatformOrgUnit ensureOrgByName(String codePrefix, String name, String dimension, String type, Long parentId, int sortNo) {
        PlatformOrgUnit existing = queryOne("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                where name = ? and type = ? and parent_id = ?
                order by id
                limit 1
                """, orgMapper(), name, type, parentId == null ? 0L : parentId);
        if (existing != null) {
            return existing;
        }
        String code = buildCode(codePrefix, name, parentId);
        return seedOrg(code, name, dimension, type, parentId, sortNo);
    }

    private PlatformAccount upsertAccountFromLegacy(LegacyUser legacy) {
        PlatformAccount existing = queryOne("""
                select id, username, password, display_name, phone, email, is_manager, is_tuanwei, is_tuangan, enabled
                from platform_account
                where username = ?
                """, accountMapper(), legacy.username);

        PlatformAccount account = existing == null ? new PlatformAccount() : existing;
        account.username = legacy.username;
        account.password = StringUtils.hasText(legacy.password) ? legacy.password : (StringUtils.hasText(account.password) ? account.password : "123456");
        account.displayName = StringUtils.hasText(legacy.name) ? legacy.name : legacy.username;
        account.phone = StringUtils.hasText(account.phone) ? account.phone : "";
        account.email = StringUtils.hasText(account.email) ? account.email : "";
        account.enabled = legacy.enabled;
        return saveAccount(account);
    }

    private String cleanText(String text) {
        return StringUtils.hasText(text) ? text.trim().replaceAll("\\s+", " ") : "";
    }

    private String buildCode(String prefix, String name, Long parentId) {
        String normalized = cleanText(name).toUpperCase().replaceAll("[^A-Z0-9]+", "_");
        if (!StringUtils.hasText(normalized)) {
            normalized = "NAME";
        }
        normalized = normalized.replaceAll("^_+", "").replaceAll("_+$", "");
        if (!StringUtils.hasText(normalized)) {
            normalized = "NAME";
        }
        String hash = Integer.toHexString(Objects.hash(name, parentId)).toUpperCase();
        String base = (prefix + "_" + normalized).toUpperCase();
        if (base.length() > 44) {
            base = base.substring(0, 44);
        }
        return (base + "_" + hash).replaceAll("[^A-Z0-9_\\-]", "_");
    }

    private Long findAnyRootOrgId() {
        Long rootId = jdbc.queryForObject("""
                select id from platform_org_unit
                where parent_id = 0
                order by id
                limit 1
                """, Long.class);
        return rootId == null ? 1L : rootId;
    }

    private static class LegacyUser {
        private Long id;
        private String username;
        private String password;
        private String name;
        private String roleCode;
        private String branchName;
        private String deptName;
        private boolean enabled;
    }

    private static class LegacyUserProfile {
        private String name;
        private String branchName;
        private String deptName;
        private Role role;
    }

    private static class UserAccountRecord {
        private Long id;
        private String username;
        private String password;
        private String roleCode;
        private String branchName;
        private String deptName;
        private boolean enabled;
    }

    private void validateOrg(PlatformOrgUnit req) {
        if (req == null) {
            throw new AppException(400, "org payload is required");
        }
        req.code = normalizeCode(req.code, "org code");
        req.name = normalizeText(req.name, "org name", 128);
        req.dimension = StringUtils.hasText(req.dimension) ? req.dimension.trim().toUpperCase() : DEFAULT_DIMENSION;
        req.type = normalizeCode(req.type, "org type");
        req.parentId = req.parentId == null ? 0L : req.parentId;
        req.sortNo = req.sortNo <= 0 ? 1 : req.sortNo;
        ensureOrgCodeUnique(req.id, req.code);
    }

    private void ensureOrgCodeUnique(Long id, String code) {
        if (demoMode) {
            boolean exists = demoOrgMap.values().stream()
                    .anyMatch(item -> code.equalsIgnoreCase(item.code) && !Objects.equals(item.id, id));
            if (exists) {
                throw new AppException(400, "org code already exists");
            }
            return;
        }
        Integer count = jdbc.queryForObject("""
                select count(1) from platform_org_unit where upper(code) = upper(?) and (? is null or id <> ?)
                """, Integer.class, code, id, id);
        if (count != null && count > 0) {
            throw new AppException(400, "org code already exists");
        }
    }

    private void validateRole(PlatformRole req) {
        if (req == null) {
            throw new AppException(400, "role payload is required");
        }
        req.code = normalizeCode(req.code, "role code");
        req.name = normalizeText(req.name, "role name", 128);
        req.description = normalizeOptionalText(req.description, 500);
        ensureRoleCodeUnique(req.id, req.code);

        if (req.id != null) {
            PlatformRole old = findRoleById(req.id);
            if (old == null) {
                throw new AppException(404, "role not found");
            }
            req.builtin = old.builtin;
        }
    }

    private void ensureRoleCodeUnique(Long id, String code) {
        if (demoMode) {
            boolean exists = demoRoleMap.values().stream()
                    .anyMatch(item -> code.equalsIgnoreCase(item.code) && !Objects.equals(item.id, id));
            if (exists) {
                throw new AppException(400, "role code already exists");
            }
            return;
        }
        Integer count = jdbc.queryForObject("""
                select count(1) from platform_role where upper(code) = upper(?) and (? is null or id <> ?)
                """, Integer.class, code, id, id);
        if (count != null && count > 0) {
            throw new AppException(400, "role code already exists");
        }
    }

    private void validateScope(PlatformRoleScope scope) {
        if (!Set.of("ALL", "SELF_ONLY", "SELF_AND_DESC", "CUSTOM").contains(scope.scopeType)) {
            throw new AppException(400, "invalid scopeType");
        }
        if (!"ALL".equals(scope.scopeType) && (scope.orgUnitId == null || scope.orgUnitId <= 0)) {
            throw new AppException(400, "orgUnitId is required for this scopeType");
        }
        if (scope.orgUnitId != null && scope.orgUnitId > 0 && findOrgById(scope.orgUnitId) == null) {
            throw new AppException(400, "scope orgUnit does not exist");
        }
    }

    private void validateAccount(PlatformAccount req) {
        if (req == null) {
            throw new AppException(400, "account payload is required");
        }
        req.username = normalizeCode(req.username, "username");
        req.displayName = normalizeText(req.displayName, "displayName", 128);
        req.phone = normalizeOptionalText(req.phone, 64);
        req.email = normalizeOptionalText(req.email, 128);
        req.password = normalizeOptionalText(req.password, 128);
        ensureAccountUsernameUnique(req.id, req.username);
    }

    private void ensureAccountUsernameUnique(Long id, String username) {
        if (demoMode) {
            boolean exists = demoAccountMap.values().stream()
                    .anyMatch(item -> username.equalsIgnoreCase(item.username) && !Objects.equals(item.id, id));
            if (exists) {
                throw new AppException(400, "username already exists");
            }
            return;
        }
        Integer count = jdbc.queryForObject("""
                select count(1) from platform_account where upper(username) = upper(?) and (? is null or id <> ?)
                """, Integer.class, username, id, id);
        if (count != null && count > 0) {
            throw new AppException(400, "username already exists");
        }
    }

    private String normalizeCode(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new AppException(400, fieldName + " is required");
        }
        String code = value.trim().toUpperCase().replaceAll("[^A-Z0-9_\\-]", "_");
        if (code.length() > 64) {
            code = code.substring(0, 64);
        }
        return code;
    }

    private String normalizeText(String value, String fieldName, int maxLen) {
        if (!StringUtils.hasText(value)) {
            throw new AppException(400, fieldName + " is required");
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() > maxLen) {
            normalized = normalized.substring(0, maxLen);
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

    private void bindOrg(PreparedStatement ps, PlatformOrgUnit req, String path, int level) throws java.sql.SQLException {
        ps.setString(1, req.code);
        ps.setString(2, req.name);
        ps.setString(3, req.dimension);
        ps.setString(4, req.type);
        ps.setLong(5, req.parentId == null ? 0L : req.parentId);
        ps.setString(6, path);
        ps.setInt(7, level);
        ps.setInt(8, req.sortNo);
        ps.setBoolean(9, req.enabled);
        ps.setString(10, req.extJson);
    }

    private void rebuildOrgTreePathsJdbc() {
        List<PlatformOrgUnit> all = jdbc.query("""
                select id, code, name, dimension, type, parent_id, path, level_no, sort_no, enabled, ext_json
                from platform_org_unit
                order by sort_no, id
                """, orgMapper());
        Map<Long, List<PlatformOrgUnit>> children = buildChildrenMap(all);
        List<PlatformOrgUnit> roots = all.stream()
                .filter(item -> item.parentId == null || item.parentId <= 0)
                .sorted(Comparator.comparingInt((PlatformOrgUnit item) -> item.sortNo).thenComparing(item -> item.id))
                .toList();

        for (PlatformOrgUnit root : roots) {
            dfsUpdateOrg(root, "/" + root.id + "/", 1, children);
        }
    }

    private void rebuildOrgTreePathsDemo() {
        List<PlatformOrgUnit> all = demoOrgMap.values().stream()
                .sorted(Comparator.comparing((PlatformOrgUnit item) -> item.id))
                .toList();
        Map<Long, List<PlatformOrgUnit>> children = buildChildrenMap(all);
        List<PlatformOrgUnit> roots = all.stream()
                .filter(item -> item.parentId == null || item.parentId <= 0)
                .sorted(Comparator.comparingInt((PlatformOrgUnit item) -> item.sortNo).thenComparing(item -> item.id))
                .toList();

        for (PlatformOrgUnit root : roots) {
            dfsFillDemo(root, "/" + root.id + "/", 1, children);
        }
    }

    private Map<Long, List<PlatformOrgUnit>> buildChildrenMap(List<PlatformOrgUnit> all) {
        Map<Long, List<PlatformOrgUnit>> children = new HashMap<>();
        for (PlatformOrgUnit item : all) {
            Long parentId = item.parentId == null ? 0L : item.parentId;
            children.computeIfAbsent(parentId, k -> new ArrayList<>()).add(item);
        }
        for (List<PlatformOrgUnit> list : children.values()) {
            list.sort(Comparator.comparingInt((PlatformOrgUnit item) -> item.sortNo).thenComparing(item -> item.id));
        }
        return children;
    }

    private void dfsUpdateOrg(PlatformOrgUnit node, String path, int level, Map<Long, List<PlatformOrgUnit>> children) {
        jdbc.update("update platform_org_unit set path = ?, level_no = ? where id = ?", path, level, node.id);
        for (PlatformOrgUnit child : children.getOrDefault(node.id, List.of())) {
            if (Objects.equals(child.id, node.id)) {
                continue;
            }
            dfsUpdateOrg(child, path + child.id + "/", level + 1, children);
        }
    }

    private void dfsFillDemo(PlatformOrgUnit node, String path, int level, Map<Long, List<PlatformOrgUnit>> children) {
        PlatformOrgUnit target = demoOrgMap.get(node.id);
        if (target == null) {
            return;
        }
        target.path = path;
        target.level = level;
        for (PlatformOrgUnit child : children.getOrDefault(node.id, List.of())) {
            if (Objects.equals(child.id, node.id)) {
                continue;
            }
            dfsFillDemo(child, path + child.id + "/", level + 1, children);
        }
    }

    private Map<Long, Map<String, String>> listRoleAttributesByRole() {
        Map<Long, Map<String, String>> map = new HashMap<>();
        if (demoMode) {
            for (Map.Entry<Long, Map<String, String>> entry : demoRoleAttrMap.entrySet()) {
                map.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
            }
            return map;
        }
        jdbc.query("""
                select role_id, attr_key, attr_value
                from platform_role_attr_val
                """, rs -> {
            Long roleId = rs.getLong("role_id");
            String key = rs.getString("attr_key");
            String value = rs.getString("attr_value");
            map.computeIfAbsent(roleId, k -> new LinkedHashMap<>()).put(key, value);
        });
        return map;
    }

    private Map<Long, List<PlatformRoleScope>> listRoleScopesByRole() {
        List<PlatformRoleScope> list;
        if (demoMode) {
            list = demoScopeMap.values().stream().map(this::copyScope).toList();
        } else {
            list = jdbc.query("""
                    select id, role_id, module_code, scope_type, org_unit_id, enabled
                    from platform_role_scope
                    where enabled = 1
                    order by id
                    """, scopeMapper());
        }
        Map<Long, List<PlatformRoleScope>> map = new HashMap<>();
        for (PlatformRoleScope scope : list) {
            map.computeIfAbsent(scope.roleId, k -> new ArrayList<>()).add(scope);
        }
        return map;
    }

    private Map<Long, List<PlatformAccountRoleBinding>> listBindingsByAccount() {
        List<PlatformAccountRoleBinding> list;
        if (demoMode) {
            list = demoBindingMap.values().stream().map(this::copyBinding).toList();
        } else {
            list = jdbc.query("""
                    select id, account_id, role_id, org_unit_id
                    from platform_account_role
                    order by id
                    """, bindingMapper());
        }
        Map<Long, List<PlatformAccountRoleBinding>> map = new HashMap<>();
        for (PlatformAccountRoleBinding item : list) {
            map.computeIfAbsent(item.accountId, k -> new ArrayList<>()).add(item);
        }
        return map;
    }

    private PlatformOrgUnit copyOrg(PlatformOrgUnit source) {
        PlatformOrgUnit target = new PlatformOrgUnit();
        target.id = source.id;
        target.code = source.code;
        target.name = source.name;
        target.dimension = source.dimension;
        target.type = source.type;
        target.parentId = source.parentId;
        target.path = source.path;
        target.level = source.level;
        target.sortNo = source.sortNo;
        target.enabled = source.enabled;
        target.extJson = source.extJson;
        return target;
    }

    private PlatformRole copyRole(PlatformRole source) {
        PlatformRole target = new PlatformRole();
        target.id = source.id;
        target.code = source.code;
        target.name = source.name;
        target.description = source.description;
        target.enabled = source.enabled;
        target.builtin = source.builtin;
        return target;
    }

    private PlatformRoleAttrDef copyAttrDef(PlatformRoleAttrDef source) {
        PlatformRoleAttrDef target = new PlatformRoleAttrDef();
        target.id = source.id;
        target.attrKey = source.attrKey;
        target.attrName = source.attrName;
        target.valueType = source.valueType;
        target.optionsJson = source.optionsJson;
        target.sortNo = source.sortNo;
        target.enabled = source.enabled;
        return target;
    }

    private PlatformRoleScope copyScope(PlatformRoleScope source) {
        PlatformRoleScope target = new PlatformRoleScope();
        target.id = source.id;
        target.roleId = source.roleId;
        target.moduleCode = source.moduleCode;
        target.scopeType = source.scopeType;
        target.orgUnitId = source.orgUnitId;
        target.enabled = source.enabled;
        return target;
    }

    private PlatformAccount copyAccount(PlatformAccount source) {
        PlatformAccount target = new PlatformAccount();
        target.id = source.id;
        target.username = source.username;
        target.password = source.password;
        target.displayName = source.displayName;
        target.phone = source.phone;
        target.email = source.email;
        target.manager = source.manager;
        target.tuanwei = source.tuanwei;
        target.tuangan = source.tuangan;
        target.enabled = source.enabled;
        return target;
    }

    private PlatformAccountRoleBinding copyBinding(PlatformAccountRoleBinding source) {
        PlatformAccountRoleBinding target = new PlatformAccountRoleBinding();
        target.id = source.id;
        target.accountId = source.accountId;
        target.roleId = source.roleId;
        target.orgUnitId = source.orgUnitId;
        return target;
    }

    private RowMapper<PlatformOrgUnit> orgMapper() {
        return (rs, rowNum) -> {
            PlatformOrgUnit item = new PlatformOrgUnit();
            item.id = rs.getLong("id");
            item.code = rs.getString("code");
            item.name = rs.getString("name");
            item.dimension = rs.getString("dimension");
            item.type = rs.getString("type");
            item.parentId = rs.getLong("parent_id");
            item.path = rs.getString("path");
            item.level = rs.getInt("level_no");
            item.sortNo = rs.getInt("sort_no");
            item.enabled = rs.getBoolean("enabled");
            item.extJson = rs.getString("ext_json");
            return item;
        };
    }

    private RowMapper<PlatformRole> roleMapper() {
        return (rs, rowNum) -> {
            PlatformRole item = new PlatformRole();
            item.id = rs.getLong("id");
            item.code = rs.getString("code");
            item.name = rs.getString("name");
            item.description = rs.getString("description");
            item.enabled = rs.getBoolean("enabled");
            item.builtin = rs.getBoolean("builtin");
            return item;
        };
    }

    private RowMapper<PlatformRoleAttrDef> attrDefMapper() {
        return (rs, rowNum) -> {
            PlatformRoleAttrDef item = new PlatformRoleAttrDef();
            item.id = rs.getLong("id");
            item.attrKey = rs.getString("attr_key");
            item.attrName = rs.getString("attr_name");
            item.valueType = rs.getString("value_type");
            item.optionsJson = rs.getString("options_json");
            item.sortNo = rs.getInt("sort_no");
            item.enabled = rs.getBoolean("enabled");
            return item;
        };
    }

    private RowMapper<PlatformRoleScope> scopeMapper() {
        return (rs, rowNum) -> {
            PlatformRoleScope item = new PlatformRoleScope();
            item.id = rs.getLong("id");
            item.roleId = rs.getLong("role_id");
            item.moduleCode = rs.getString("module_code");
            item.scopeType = rs.getString("scope_type");
            Long orgId = rs.getLong("org_unit_id");
            item.orgUnitId = rs.wasNull() ? null : orgId;
            item.enabled = rs.getBoolean("enabled");
            return item;
        };
    }

    private RowMapper<PlatformAccount> accountMapper() {
        return (rs, rowNum) -> {
            PlatformAccount item = new PlatformAccount();
            item.id = rs.getLong("id");
            item.username = rs.getString("username");
            item.password = rs.getString("password");
            item.displayName = rs.getString("display_name");
            item.phone = rs.getString("phone");
            item.email = rs.getString("email");
            item.manager = rs.getBoolean("is_manager");
            item.tuanwei = rs.getBoolean("is_tuanwei");
            item.tuangan = rs.getBoolean("is_tuangan");
            item.enabled = rs.getBoolean("enabled");
            return item;
        };
    }

    private void ensureAccountColumns() {
        ensureAccountColumn("is_manager", "alter table platform_account add column is_manager tinyint(1) not null default 0");
        ensureAccountColumn("is_tuanwei", "alter table platform_account add column is_tuanwei tinyint(1) not null default 0");
        ensureAccountColumn("is_tuangan", "alter table platform_account add column is_tuangan tinyint(1) not null default 0");
    }

    private void ensureAccountColumn(String columnName, String ddl) {
        Integer count = jdbc.queryForObject("""
                select count(1)
                from information_schema.columns
                where table_schema = database()
                  and table_name = 'platform_account'
                  and column_name = ?
                """, Integer.class, columnName);
        if (count == null || count <= 0) {
            jdbc.execute(ddl);
        }
    }

    private RowMapper<PlatformAccountRoleBinding> bindingMapper() {
        return (rs, rowNum) -> {
            PlatformAccountRoleBinding item = new PlatformAccountRoleBinding();
            item.id = rs.getLong("id");
            item.accountId = rs.getLong("account_id");
            item.roleId = rs.getLong("role_id");
            item.orgUnitId = rs.getLong("org_unit_id");
            return item;
        };
    }

    private <T> T queryOne(String sql, RowMapper<T> mapper, Object... args) {
        try {
            return jdbc.queryForObject(sql, mapper, args);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }
}




