package com.zuo.app.controller;

import com.zuo.app.dto.UserImportRow;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.platform.model.PlatformAccountView;
import com.zuo.app.platform.model.PlatformOrgUnit;
import com.zuo.app.platform.service.PlatformStore;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import com.zuo.app.service.ScoreService;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final InMemoryStore store;
    private final AccessService access;
    private final ScoreService scoreService;
    private final PlatformStore platformStore;

    public UserController(InMemoryStore store, AccessService access, ScoreService scoreService, PlatformStore platformStore) {
        this.store = store;
        this.access = access;
        this.scoreService = scoreService;
        this.platformStore = platformStore;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        Map<Long, Double> monthScoreMap = scoreService.buildCurrentMonthScoreMap();
        Map<Long, Double> yearScoreMap = scoreService.buildCurrentYearScoreMap();
        Map<String, PlatformAccountView> platformAccounts = platformStore.listAccountViews().stream()
                .filter(item -> item != null && StringUtils.hasText(item.username))
                .collect(Collectors.toMap(item -> item.username.trim().toUpperCase(), item -> item, (a, b) -> a));
        List<Map<String, Object>> data = store.listUsers().stream()
                .filter(user -> access.canViewUser(login, user))
                .map(user -> toSafeMap(
                        user,
                        monthScoreMap.getOrDefault(user.id, 100.0),
                        yearScoreMap.getOrDefault(user.id, 100.0),
                        platformAccounts.get(normalizeUsername(user.username))
                ))
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> create(@RequestBody UserAccount req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);
        validate(req);

        if (login.role == Role.BRANCH_ADMIN) {
            if (req.role == Role.ROOT_ADMIN) {
                throw new AppException(403, "科室管理员不能创建党总支管理员");
            }
            if (req.role == Role.BRANCH_ADMIN || req.role == Role.DEPT_LEADER) {
                throw new AppException(403, "科室管理员只能创建职员");
            }
            req.branch = login.branch;
            req.dept = login.dept;
        }

        if (store.existsUsername(req.username)) {
            throw new AppException(400, "用户名已存在");
        }

        req.id = null;
        req.enabled = true;
        UserAccount saved = store.saveUser(req);
        return ApiResponse.ok("创建成功", toSafeMap(saved));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody UserAccount req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        UserAccount current = store.findUserById(id);
        if (current == null) {
            throw new AppException(404, "用户不存在");
        }
        assertCanEditUser(login, current);

        if (StringUtils.hasText(req.username)) {
            String nextUsername = req.username.trim();
            if (!nextUsername.equals(current.username) && store.existsUsername(nextUsername)) {
                throw new AppException(400, "用户名已存在");
            }
            current.username = nextUsername;
        }
        if (StringUtils.hasText(req.password)) {
            current.password = req.password;
        }
        if (StringUtils.hasText(req.name)) {
            current.name = req.name;
        }

        if (login.role == Role.ROOT_ADMIN) {
            if (req.role != null) {
                current.role = req.role;
            }
            if (StringUtils.hasText(req.dept)) {
                current.dept = req.dept;
            }
            if (StringUtils.hasText(req.branch)) {
                current.branch = req.branch;
            }
        } else if (login.role == Role.BRANCH_ADMIN) {
            if (req.role != null) {
                if (req.role != Role.STAFF) {
                    throw new AppException(403, "BRANCH_ADMIN can only set role to STAFF");
                }
                current.role = req.role;
            }
            current.branch = login.branch;
            current.dept = login.dept;
        } else if (login.role == Role.DEPT_LEADER) {
            if (req.role != null && req.role != Role.STAFF) {
                throw new AppException(403, "DEPT_LEADER can only set role to STAFF");
            }
            current.role = Role.STAFF;
            current.branch = login.branch;
            current.dept = login.dept;
        }

        current.enabled = req.enabled;

        store.saveUser(current);
        return ApiResponse.ok("更新成功", toSafeMap(current));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        UserAccount user = store.findUserById(id);
        if (user == null) {
            throw new AppException(404, "用户不存在");
        }
        if ((login.role == Role.BRANCH_ADMIN || login.role == Role.DEPT_LEADER) && !access.canManageUser(login, user)) {
            throw new AppException(403, "无权限删除该用户");
        }
        if (store.hasEventByUserId(id)) {
            throw new AppException(400, "该用户存在关联事件，无法删除");
        }

        store.deleteUser(id);
        return ApiResponse.ok("删除成功", null);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importUsers(@RequestParam("file") MultipartFile file, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        List<UserImportRow> rows = ExcelUtil.readUsers(file);
        int success = 0;
        int failed = 0;

        for (UserImportRow row : rows) {
            try {
                UserAccount user = new UserAccount();
                user.username = row.username;
                user.password = StringUtils.hasText(row.password) ? row.password : "123456";
                user.name = row.name;
                user.role = row.role == null ? Role.STAFF : row.role;
                user.branch = StringUtils.hasText(row.branch) ? row.branch : login.branch;
                user.dept = row.dept;
                user.enabled = true;

                if (login.role == Role.BRANCH_ADMIN) {
                    if (user.role == Role.ROOT_ADMIN || user.role == Role.BRANCH_ADMIN) {
                        failed++;
                        continue;
                    }
                    user.branch = login.branch;
                    user.dept = login.dept;
                }

                if (!store.existsUsername(user.username)) {
                    store.saveUser(user);
                    success++;
                } else {
                    failed++;
                }
            } catch (Exception e) {
                failed++;
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("failed", failed);
        return ApiResponse.ok("导入完成", result);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=users-template.xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(ExcelUtil.userTemplate());
    }

    @PostMapping("/me/password")
    public ApiResponse<Object> changeMyPassword(@RequestBody ChangePasswordRequest req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        if (login.id == null) {
            throw new AppException(401, "please login first");
        }
        if (req == null || !StringUtils.hasText(req.oldPassword)
                || !StringUtils.hasText(req.newPassword)
                || !StringUtils.hasText(req.confirmPassword)) {
            throw new AppException(400, "oldPassword/newPassword/confirmPassword are required");
        }
        String oldPassword = req.oldPassword.trim();
        String newPassword = req.newPassword.trim();
        String confirmPassword = req.confirmPassword.trim();
        if (!newPassword.equals(confirmPassword)) {
            throw new AppException(400, "newPassword and confirmPassword do not match");
        }
        if (newPassword.length() < 6) {
            throw new AppException(400, "newPassword must be at least 6 characters");
        }

        UserAccount current = store.findUserById(login.id);
        if (current == null || !current.enabled) {
            throw new AppException(404, "account does not exist");
        }
        if (!Objects.equals(current.password, oldPassword)) {
            throw new AppException(400, "oldPassword is incorrect");
        }
        current.password = newPassword;
        store.saveUser(current);
        platformStore.updateAccountPasswordByUsername(current.username, newPassword);
        return ApiResponse.ok("password updated", null);
    }

    @PostMapping({"/annual-score-summary", "/reset-month-score"})
    public ApiResponse<Map<String, Object>> annualScoreSummary(
            @RequestParam(name = "year", required = false) Integer year,
            HttpSession session
    ) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN);

        int targetYear = year == null ? LocalDate.now().getYear() : year;
        int carriedUsers = scoreService.summarizeYearAndCarryToNext(targetYear, login);
        Map<String, Object> result = new HashMap<>();
        result.put("year", targetYear);
        result.put("nextYear", targetYear + 1);
        result.put("carriedUsers", carriedUsers);
        result.put("resetUsers", carriedUsers);
        result.put("operateDate", LocalDate.now().toString());
        return ApiResponse.ok("年度分数总结完成", result);
    }

    private Map<String, Object> toSafeMap(UserAccount user) {
        PlatformAccountView platformAccount = platformStore.listAccountViews().stream()
                .filter(item -> item != null && normalizeUsername(item.username).equals(normalizeUsername(user.username)))
                .findFirst()
                .orElse(null);
        return toSafeMap(user, calcCurrentMonthScore(user.id), calcCurrentYearScore(user.id), platformAccount);
    }

    private Map<String, Object> toSafeMap(UserAccount user, double monthScore, double yearScore, PlatformAccountView platformAccount) {
        Map<String, Object> item = new HashMap<>();
        item.put("id", user.id);
        item.put("username", user.username);
        item.put("name", user.name);
        item.put("role", user.role);
        item.put("roleLabel", user.role.getLabel());
        item.put("branch", user.branch);
        item.put("dept", resolveDisplayDept(user, platformAccount));
        item.put("enabled", user.enabled);
        item.put("monthScore", scoreService.roundTo1(monthScore));
        item.put("yearScore", scoreService.roundTo1(yearScore));
        boolean manager = access.isManagerSubject(user);
        item.put("manager", manager);
        item.put("tuanwei", platformAccount != null && platformAccount.tuanwei);
        item.put("tuangan", platformAccount != null && platformAccount.tuangan);
        item.put("platformRoleStatus", resolvePlatformRoleStatus(platformAccount));
        item.put("platformRoleNames", resolvePlatformRoleNames(platformAccount));
        return item;
    }

    private String resolvePlatformRoleStatus(PlatformAccountView platformAccount) {
        if (platformAccount == null || platformAccount.roleBindings == null || platformAccount.roleBindings.isEmpty()) {
            return "未绑定";
        }
        if (!platformAccount.enabled) {
            return "停用";
        }
        return "启用";
    }

    private List<String> resolvePlatformRoleNames(PlatformAccountView platformAccount) {
        if (platformAccount == null || platformAccount.roleBindings == null) {
            return Collections.emptyList();
        }
        Map<Long, String> roleNameMap = platformStore.listRoleViews().stream()
                .collect(Collectors.toMap(role -> role.id, role -> role.name, (a, b) -> a));
        return platformAccount.roleBindings.stream()
                .map(binding -> roleNameMap.get(binding.roleId))
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private String normalizeUsername(String username) {
        return StringUtils.hasText(username) ? username.trim().toUpperCase() : "";
    }

    private String resolveDisplayDept(UserAccount user, PlatformAccountView platformAccount) {
        if (platformAccount == null || platformAccount.roleBindings == null || platformAccount.roleBindings.isEmpty()) {
            return user.dept;
        }
        Optional<String> scopedDept = platformAccount.roleBindings.stream()
                .filter(Objects::nonNull)
                .map(binding -> platformStore.findOrgById(binding.orgUnitId))
                .filter(Objects::nonNull)
                .filter(org -> org.enabled)
                .sorted((a, b) -> Integer.compare(
                        b.level > 0 ? b.level : 0,
                        a.level > 0 ? a.level : 0
                ))
                .map(this::normalizeOrgName)
                .filter(StringUtils::hasText)
                .findFirst();
        return scopedDept.orElse(user.dept);
    }

    private String normalizeOrgName(PlatformOrgUnit org) {
        if (org == null || !StringUtils.hasText(org.name)) {
            return "";
        }
        return org.name.trim();
    }

    public static class ChangePasswordRequest {
        public String oldPassword;
        public String newPassword;
        public String confirmPassword;
    }

    private double calcCurrentMonthScore(Long userId) {
        if (userId == null) {
            return 100.0;
        }
        return scoreService.buildCurrentMonthScoreMap().getOrDefault(userId, 100.0);
    }

    private double calcCurrentYearScore(Long userId) {
        if (userId == null) {
            return 100.0;
        }
        return scoreService.buildCurrentYearScoreMap().getOrDefault(userId, 100.0);
    }

    private void validate(UserAccount req) {
        if (req == null || !StringUtils.hasText(req.username) || !StringUtils.hasText(req.password)
                || !StringUtils.hasText(req.name) || req.role == null || !StringUtils.hasText(req.branch)
                || !StringUtils.hasText(req.dept)) {
            throw new AppException(400, "用户参数不完整");
        }
    }

    private void assertCanEditUser(SessionUser login, UserAccount target) {
        if (login.role == Role.ROOT_ADMIN) {
            if (target.role == Role.ROOT_ADMIN) {
                throw new AppException(403, "ROOT_ADMIN cannot edit ROOT_ADMIN");
            }
            return;
        }

        if (login.role == Role.BRANCH_ADMIN) {
            if (!access.canManageUser(login, target)) {
                throw new AppException(403, "BRANCH_ADMIN can only edit manageable staff");
            }
            return;
        }

        if (login.role == Role.DEPT_LEADER) {
            if (!access.canManageUser(login, target)) {
                throw new AppException(403, "DEPT_LEADER can only edit manageable staff");
            }
            return;
        }

        throw new AppException(403, "No permission");
    }
}