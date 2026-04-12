package com.zuo.app.controller;

import com.zuo.app.dto.UserImportRow;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final InMemoryStore store;
    private final AccessService access;
    private final ScoreService scoreService;

    public UserController(InMemoryStore store, AccessService access, ScoreService scoreService) {
        this.store = store;
        this.access = access;
        this.scoreService = scoreService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        Map<Long, Double> monthScoreMap = scoreService.buildCurrentMonthScoreMap();
        Map<Long, Double> yearScoreMap = scoreService.buildCurrentYearScoreMap();
        List<Map<String, Object>> data = store.listUsers().stream()
                .filter(user -> access.canViewUser(login, user))
                .map(user -> toSafeMap(
                        user,
                        monthScoreMap.getOrDefault(user.id, 100.0),
                        yearScoreMap.getOrDefault(user.id, 100.0)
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
                throw new AppException(403, "\u79d1\u5ba4\u7ba1\u7406\u5458\u4e0d\u80fd\u521b\u5efa\u515a\u603b\u652f\u7ba1\u7406\u5458");
            }
            if (req.role == Role.BRANCH_ADMIN) {
                throw new AppException(403, "\u79d1\u5ba4\u7ba1\u7406\u5458\u4e0d\u80fd\u521b\u5efa\u79d1\u5ba4\u7ba1\u7406\u5458");
            }
            req.branch = login.branch;
            req.dept = login.dept;
        }

        if (store.existsUsername(req.username)) {
            throw new AppException(400, "\u7528\u6237\u540d\u5df2\u5b58\u5728");
        }

        req.id = null;
        req.enabled = true;
        UserAccount saved = store.saveUser(req);
        return ApiResponse.ok("\u521b\u5efa\u6210\u529f", toSafeMap(saved));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody UserAccount req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN, Role.DEPT_LEADER);

        UserAccount current = store.findUserById(id);
        if (current == null) {
            throw new AppException(404, "\u7528\u6237\u4e0d\u5b58\u5728");
        }
        assertCanEditUser(login, current);

        if (StringUtils.hasText(req.username)) {
            String nextUsername = req.username.trim();
            if (!nextUsername.equals(current.username) && store.existsUsername(nextUsername)) {
                throw new AppException(400, "\u7528\u6237\u540d\u5df2\u5b58\u5728");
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
                if (req.role != Role.STAFF && req.role != Role.DEPT_LEADER) {
                    throw new AppException(403, "BRANCH_ADMIN can only set role to STAFF or DEPT_LEADER");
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
        return ApiResponse.ok("\u66f4\u65b0\u6210\u529f", toSafeMap(current));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        UserAccount user = store.findUserById(id);
        if (user == null) {
            throw new AppException(404, "\u7528\u6237\u4e0d\u5b58\u5728");
        }
        if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(user.dept)) {
            throw new AppException(403, "\u79d1\u5ba4\u7ba1\u7406\u5458\u53ea\u80fd\u5220\u9664\u672c\u79d1\u5ba4\u7528\u6237");
        }
        if (store.hasEventByUserId(id)) {
            throw new AppException(400, "\u8be5\u7528\u6237\u5b58\u5728\u5173\u8054\u4e8b\u4ef6\uff0c\u65e0\u6cd5\u5220\u9664");
        }

        store.deleteUser(id);
        return ApiResponse.ok("\u5220\u9664\u6210\u529f", null);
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
        return ApiResponse.ok("\u5bfc\u5165\u5b8c\u6210", result);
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
        return toSafeMap(user, calcCurrentMonthScore(user.id), calcCurrentYearScore(user.id));
    }

    private Map<String, Object> toSafeMap(UserAccount user, double monthScore, double yearScore) {
        Map<String, Object> item = new HashMap<>();
        item.put("id", user.id);
        item.put("username", user.username);
        item.put("name", user.name);
        item.put("role", user.role);
        item.put("roleLabel", user.role.getLabel());
        item.put("branch", user.branch);
        item.put("dept", user.dept);
        item.put("enabled", user.enabled);
        item.put("monthScore", scoreService.roundTo1(monthScore));
        item.put("yearScore", scoreService.roundTo1(yearScore));
        return item;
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
            throw new AppException(400, "\u7528\u6237\u53c2\u6570\u4e0d\u5b8c\u6574");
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
            if (!login.dept.equals(target.dept)) {
                throw new AppException(403, "BRANCH_ADMIN can only edit users in same dept");
            }
            if (target.role == Role.ROOT_ADMIN || target.role == Role.BRANCH_ADMIN) {
                throw new AppException(403, "BRANCH_ADMIN can only edit dept leader or staff");
            }
            return;
        }

        if (login.role == Role.DEPT_LEADER) {
            if (!login.dept.equals(target.dept)) {
                throw new AppException(403, "DEPT_LEADER can only edit users in same dept");
            }
            if (target.role != Role.STAFF) {
                throw new AppException(403, "DEPT_LEADER can only edit staff");
            }
            return;
        }

        throw new AppException(403, "No permission");
    }
}

