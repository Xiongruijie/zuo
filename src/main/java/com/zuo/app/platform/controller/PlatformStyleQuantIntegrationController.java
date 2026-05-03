package com.zuo.app.platform.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.platform.model.PlatformAccountView;
import com.zuo.app.platform.model.PlatformOrgUnit;
import com.zuo.app.platform.model.PlatformRoleScope;
import com.zuo.app.platform.model.PlatformRoleView;
import com.zuo.app.platform.service.PlatformStore;
import com.zuo.app.service.AccessService;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/platform/integration/style-quant")
public class PlatformStyleQuantIntegrationController {

    private final AccessService access;
    private final PlatformStore store;

    public PlatformStyleQuantIntegrationController(AccessService access, PlatformStore store) {
        this.access = access;
        this.store = store;
    }

    @GetMapping("/org-units")
    public ApiResponse<List<PlatformOrgUnit>> orgUnits(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();
        return ApiResponse.ok(store.listOrgUnits());
    }

    @GetMapping("/roles")
    public ApiResponse<List<Map<String, Object>>> roles(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();

        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlatformRoleView role : store.listRoleViews()) {
            Map<String, Object> row = new LinkedHashMap<>();
            String persona = normalizePersona(role);
            row.put("id", role.id);
            row.put("code", role.code);
            row.put("name", role.name);
            row.put("enabled", role.enabled);
            row.put("builtin", role.builtin);
            row.put("personaType", persona);
            row.put("canUseStyleQuant", canUseStyleQuant(role));
            row.put("canManageManagerQuant", "MANAGER".equals(persona) && hasLevelOneScope(role));
            row.put("scopeSummary", role.scopes);
            rows.add(row);
        }
        rows.sort(Comparator.comparing(item -> String.valueOf(item.get("code"))));
        return ApiResponse.ok(rows);
    }

    @GetMapping("/accounts")
    public ApiResponse<List<Map<String, Object>>> accounts(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();
        List<PlatformRoleView> roles = store.listRoleViews();
        Map<Long, PlatformRoleView> roleById = new HashMap<>();
        for (PlatformRoleView role : roles) {
            if (role != null && role.id != null) {
                roleById.put(role.id, role);
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlatformAccountView account : store.listAccountViews()) {
            Map<String, Object> row = new LinkedHashMap<>();
            boolean manager = Boolean.TRUE.equals(store.resolveManagerFlagByUsername(account.username));
            row.put("id", account.id);
            row.put("username", account.username);
            row.put("displayName", account.displayName);
            row.put("enabled", account.enabled);
            row.put("manager", manager);
            row.put("tuanwei", account.tuanwei);
            row.put("tuangan", account.tuangan);
            row.put("styleQuantSubject", manager ? "MANAGER" : "STAFF");
            row.put("canManageManagerQuant", store.canManageManagerQuantByUsername(account.username));
            row.put("roleBindings", account.roleBindings);

            List<String> roleNames = new ArrayList<>();
            if (account.roleBindings != null) {
                for (var binding : account.roleBindings) {
                    PlatformRoleView role = roleById.get(binding.roleId);
                    if (role != null && StringUtils.hasText(role.name)) {
                        roleNames.add(role.name.trim());
                    }
                }
            }
            row.put("roleNames", roleNames.stream().distinct().toList());
            rows.add(row);
        }
        rows.sort(Comparator.comparing(item -> String.valueOf(item.get("username"))));
        return ApiResponse.ok(rows);
    }

    @GetMapping("/manageable-staff")
    public ApiResponse<List<String>> manageableStaff(
            @RequestParam("managerUsername") String managerUsername,
            HttpSession session
    ) {
        requireRoot(session);
        store.syncFromLegacyNow();
        List<String> result = store.listAccountViews().stream()
                .filter(item -> item != null && StringUtils.hasText(item.username))
                .map(item -> item.username.trim())
                .filter(username -> store.canManageStaffByUsername(managerUsername, username))
                .sorted()
                .toList();
        return ApiResponse.ok(result);
    }

    private SessionUser requireRoot(HttpSession session) {
        SessionUser user = access.requireLogin(session);
        access.requireAnyRole(user, Role.ROOT_ADMIN);
        return user;
    }

    private String normalizePersona(PlatformRoleView role) {
        if (role == null || role.attributes == null) {
            return "MANAGER";
        }
        String raw = role.attributes.get("PERSONA_TYPE");
        String normalized = StringUtils.hasText(raw) ? raw.trim().toUpperCase() : "";
        return "STAFF".equals(normalized) ? "STAFF" : "MANAGER";
    }

    private boolean canUseStyleQuant(PlatformRoleView role) {
        if (role == null || !role.enabled || role.scopes == null) {
            return false;
        }
        for (PlatformRoleScope scope : role.scopes) {
            if (scope == null || !scope.enabled) {
                continue;
            }
            String moduleCode = StringUtils.hasText(scope.moduleCode) ? scope.moduleCode.trim().toUpperCase() : "ALL";
            if ("ALL".equals(moduleCode) || "STYLE_QUANT".equals(moduleCode)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasLevelOneScope(PlatformRoleView role) {
        if (role == null || role.scopes == null) {
            return false;
        }
        for (PlatformRoleScope scope : role.scopes) {
            if (scope == null || !scope.enabled) {
                continue;
            }
            String scopeType = StringUtils.hasText(scope.scopeType) ? scope.scopeType.trim().toUpperCase() : "SELF_AND_DESC";
            if ("ALL".equals(scopeType)) {
                return true;
            }
            if (scope.orgUnitId == null || scope.orgUnitId <= 0) {
                continue;
            }
            PlatformOrgUnit org = store.findOrgById(scope.orgUnitId);
            if (org == null || !org.enabled) {
                continue;
            }
            if (org.level <= 1 || Objects.equals("GENERAL_BRANCH", org.type)) {
                return true;
            }
        }
        return false;
    }
}
