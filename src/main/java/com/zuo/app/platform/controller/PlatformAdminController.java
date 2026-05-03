package com.zuo.app.platform.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.platform.dto.PlatformAccountUpsertRequest;
import com.zuo.app.platform.dto.PlatformOrgUpsertRequest;
import com.zuo.app.platform.dto.PlatformRoleUpsertRequest;
import com.zuo.app.platform.model.PlatformAccount;
import com.zuo.app.platform.model.PlatformAccountView;
import com.zuo.app.platform.model.PlatformModuleItem;
import com.zuo.app.platform.model.PlatformOrgUnit;
import com.zuo.app.platform.model.PlatformRole;
import com.zuo.app.platform.model.PlatformRoleAttrDef;
import com.zuo.app.platform.model.PlatformRoleView;
import com.zuo.app.platform.service.PlatformStore;
import com.zuo.app.service.AccessService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/platform")
public class PlatformAdminController {

    private final AccessService access;
    private final PlatformStore store;

    public PlatformAdminController(AccessService access, PlatformStore store) {
        this.access = access;
        this.store = store;
    }

    @GetMapping("/modules")
    public ApiResponse<List<PlatformModuleItem>> listModules(HttpSession session) {
        SessionUser user = requireLogin(session);
        List<PlatformModuleItem> modules = new ArrayList<>();

        if (user.role == Role.ROOT_ADMIN) {
            modules.add(PlatformModuleItem.of(
                    "PLATFORM_ACCESS_CENTER",
                    "权限与角色管理",
                    "统一组织架构、角色属性、账号与角色绑定管理。",
                    "/platform/module/access-center",
                    "el-icon-s-tools",
                    "已上线"
            ));
        }

        modules.add(PlatformModuleItem.of(
                "STYLE_QUANT",
                "作风量化",
                "作风量化、事件台账、反馈与预警等业务子功能。",
                "/platform/module/style-quant",
                "el-icon-data-analysis",
                "已上线"
        ));

        PlatformModuleItem partyMeeting = PlatformModuleItem.of(
                "PARTY_MEETING",
                "组织生活管理",
                "三会一课、主题党日、会议纪要等党建业务管理。",
                "/platform/module/party-meeting",
                "el-icon-document",
                "规划中"
        );
        partyMeeting.comingSoon = true;
        modules.add(partyMeeting);

        return ApiResponse.ok(modules);
    }

    @GetMapping("/org-units")
    public ApiResponse<List<PlatformOrgUnit>> listOrgUnits(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();
        return ApiResponse.ok(store.listOrgUnits());
    }

    @PostMapping("/org-units")
    public ApiResponse<PlatformOrgUnit> createOrg(@RequestBody PlatformOrgUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformOrgUnit item = toOrg(req, null);
        return ApiResponse.ok("created", store.saveOrg(item));
    }

    @PutMapping("/org-units/{id}")
    public ApiResponse<PlatformOrgUnit> updateOrg(@PathVariable Long id, @RequestBody PlatformOrgUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformOrgUnit item = toOrg(req, id);
        return ApiResponse.ok("updated", store.saveOrg(item));
    }

    @DeleteMapping("/org-units/{id}")
    public ApiResponse<Boolean> deleteOrg(@PathVariable Long id, HttpSession session) {
        requireRoot(session);
        store.deleteOrg(id);
        return ApiResponse.ok("deleted", true);
    }

    @GetMapping("/role-attr-defs")
    public ApiResponse<List<PlatformRoleAttrDef>> listAttrDefs(HttpSession session) {
        requireRoot(session);
        return ApiResponse.ok(store.listRoleAttrDefs());
    }

    @GetMapping("/roles")
    public ApiResponse<List<PlatformRoleView>> listRoles(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();
        return ApiResponse.ok(store.listRoleViews());
    }

    @PostMapping("/roles")
    public ApiResponse<PlatformRoleView> createRole(@RequestBody PlatformRoleUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformRole role = toRole(req, null);
        PlatformRole saved = store.saveRole(role);
        store.replaceRoleAttributes(saved.id, normalizeRoleAttributes(req == null ? null : req.attributes));
        store.replaceRoleScopes(saved.id, req.scopes);
        return ApiResponse.ok("created", store.listRoleViews().stream().filter(item -> saved.id.equals(item.id)).findFirst().orElse(null));
    }

    @PutMapping("/roles/{id}")
    public ApiResponse<PlatformRoleView> updateRole(@PathVariable Long id, @RequestBody PlatformRoleUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformRole role = toRole(req, id);
        PlatformRole saved = store.saveRole(role);
        store.replaceRoleAttributes(saved.id, normalizeRoleAttributes(req == null ? null : req.attributes));
        store.replaceRoleScopes(saved.id, req.scopes);
        return ApiResponse.ok("updated", store.listRoleViews().stream().filter(item -> saved.id.equals(item.id)).findFirst().orElse(null));
    }

    @DeleteMapping("/roles/{id}")
    public ApiResponse<Boolean> deleteRole(@PathVariable Long id, HttpSession session) {
        requireRoot(session);
        store.deleteRole(id);
        return ApiResponse.ok("deleted", true);
    }

    @GetMapping("/accounts")
    public ApiResponse<List<PlatformAccountView>> listAccounts(HttpSession session) {
        requireRoot(session);
        store.syncFromLegacyNow();
        return ApiResponse.ok(store.listAccountViews());
    }

    @PostMapping("/accounts")
    public ApiResponse<PlatformAccountView> createAccount(@RequestBody PlatformAccountUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformAccount account = toAccount(req, null);
        PlatformAccount saved = store.saveAccount(account);
        store.replaceAccountRoleBindings(saved.id, req.roleBindings);
        return ApiResponse.ok("created", store.listAccountViews().stream().filter(item -> saved.id.equals(item.id)).findFirst().orElse(null));
    }

    @PutMapping("/accounts/{id}")
    public ApiResponse<PlatformAccountView> updateAccount(@PathVariable Long id, @RequestBody PlatformAccountUpsertRequest req, HttpSession session) {
        requireRoot(session);
        PlatformAccount account = toAccount(req, id);
        PlatformAccount saved = store.saveAccount(account);
        store.replaceAccountRoleBindings(saved.id, req.roleBindings);
        return ApiResponse.ok("updated", store.listAccountViews().stream().filter(item -> saved.id.equals(item.id)).findFirst().orElse(null));
    }

    @DeleteMapping("/accounts/{id}")
    public ApiResponse<Boolean> deleteAccount(@PathVariable Long id, HttpSession session) {
        requireRoot(session);
        store.deleteAccount(id);
        return ApiResponse.ok("deleted", true);
    }

    private SessionUser requireLogin(HttpSession session) {
        return access.requireLogin(session);
    }

    private SessionUser requireRoot(HttpSession session) {
        SessionUser user = requireLogin(session);
        access.requireAnyRole(user, Role.ROOT_ADMIN);
        return user;
    }

    private PlatformOrgUnit toOrg(PlatformOrgUpsertRequest req, Long id) {
        PlatformOrgUnit item = new PlatformOrgUnit();
        item.id = id;
        item.code = req == null ? null : req.code;
        item.name = req == null ? null : req.name;
        item.dimension = req == null ? null : req.dimension;
        item.type = req == null ? null : req.type;
        item.parentId = req == null ? null : req.parentId;
        item.sortNo = req == null || req.sortNo == null ? 1 : req.sortNo;
        item.enabled = req == null || req.enabled == null || req.enabled;
        item.extJson = req == null ? null : req.extJson;
        return item;
    }

    private PlatformRole toRole(PlatformRoleUpsertRequest req, Long id) {
        PlatformRole role = new PlatformRole();
        role.id = id;
        role.code = req == null ? null : req.code;
        role.name = req == null ? null : req.name;
        role.description = req == null ? null : req.description;
        role.enabled = req == null || req.enabled == null || req.enabled;
        return role;
    }

    private PlatformAccount toAccount(PlatformAccountUpsertRequest req, Long id) {
        PlatformAccount item = new PlatformAccount();
        item.id = id;
        item.username = req == null ? null : req.username;
        item.password = req == null ? null : req.password;
        item.displayName = req == null ? null : req.displayName;
        item.phone = req == null ? null : req.phone;
        item.email = req == null ? null : req.email;
        item.manager = req != null && req.manager != null && req.manager;
        item.tuanwei = req != null && req.tuanwei != null && req.tuanwei;
        item.tuangan = req != null && req.tuangan != null && req.tuangan;
        item.enabled = req == null || req.enabled == null || req.enabled;
        return item;
    }

    private Map<String, String> normalizeRoleAttributes(Map<String, String> raw) {
        Map<String, String> attrs = new LinkedHashMap<>();
        if (raw != null) {
            attrs.putAll(raw);
        }
        String persona = attrs.get("PERSONA_TYPE");
        String normalized = persona == null ? "" : persona.trim().toUpperCase();
        if (!"STAFF".equals(normalized) && !"MANAGER".equals(normalized)) {
            normalized = "MANAGER";
        }
        attrs.put("PERSONA_TYPE", normalized);
        return attrs;
    }
}
