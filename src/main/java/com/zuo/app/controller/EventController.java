package com.zuo.app.controller;

import com.zuo.app.dto.EventImportRow;
import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.EventRecord;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class EventController {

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
                .filter(e -> userId == null || userId.equals(e.ownerUserId))
                .toList();

        return ApiResponse.ok(list);
    }

    @PostMapping
    public ApiResponse<EventRecord> create(@RequestBody EventRecord req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);
        EventRecord saved = createInternal(req, login);
        return ApiResponse.ok("创建成功", saved);
    }

    @PutMapping("/{id}")
    public ApiResponse<EventRecord> update(@PathVariable Long id, @RequestBody EventRecord req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        EventRecord current = store.findEventById(id);
        if (current == null) {
            throw new AppException(404, "事件不存在");
        }
        if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(current.dept)) {
            throw new AppException(403, "科室管理员只能修改本科室事件");
        }

        if (StringUtils.hasText(req.description)) {
            current.description = req.description;
        }
        if (req.scoreDelta != 0) {
            current.scoreDelta = req.scoreDelta;
        }
        if (req.occurredAt != null) {
            current.occurredAt = req.occurredAt;
        }
        if (StringUtils.hasText(req.eventType)) {
            current.eventType = req.eventType;
        }
        if (StringUtils.hasText(req.responsibility)) {
            current.responsibility = req.responsibility;
        }
        current.categoryId = null;
        current.categoryName = null;

        store.saveEvent(current);
        return ApiResponse.ok("更新成功", current);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        EventRecord current = store.findEventById(id);
        if (current == null) {
            throw new AppException(404, "事件不存在");
        }
        if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(current.dept)) {
            throw new AppException(403, "科室管理员只能删除本科室事件");
        }
        store.deleteEvent(id);
        return ApiResponse.ok("删除成功", null);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importEvents(@RequestParam("file") MultipartFile file, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        List<EventImportRow> rows = ExcelUtil.readEvents(file);
        int success = 0;
        int failed = 0;
        StringBuilder errors = new StringBuilder();

        for (int i = 0; i < rows.size(); i++) {
            EventImportRow row = rows.get(i);
            try {
                UserAccount owner = store.findUserByUsername(row.ownerUsername);
                if (owner == null) {
                    throw new AppException(400, "责任人账号不存在");
                }

                if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(owner.dept)) {
                    throw new AppException(403, "科室管理员只能导入本科室数据");
                }

                EventRecord event = new EventRecord();
                event.description = row.description;
                event.scoreDelta = row.scoreDelta;
                event.ownerUserId = owner.id;
                event.ownerName = owner.name;
                event.ownerUsername = owner.username;
                event.branch = owner.branch;
                event.dept = owner.dept;
                event.occurredAt = row.occurredAt == null ? LocalDate.now() : row.occurredAt;
                event.eventType = StringUtils.hasText(row.eventType) ? row.eventType : (row.scoreDelta >= 0 ? "正面事件" : "负面事件");
                event.responsibility = owner.name;

                event.categoryId = null;
                event.categoryName = null;
                store.saveEvent(event);
                success++;
            } catch (Exception e) {
                failed++;
                errors.append("第").append(i + 2).append("行: ").append(e.getMessage()).append("; ");
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("failed", failed);
        result.put("errors", errors.toString());
        return ApiResponse.ok("导入完成", result);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template(HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=events-template.xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(ExcelUtil.eventTemplate());
    }

    private EventRecord createInternal(EventRecord req, SessionUser login) {
        if (req == null || !StringUtils.hasText(req.description) || req.scoreDelta == 0 || req.ownerUserId == null) {
            throw new AppException(400, "事件参数不完整");
        }

        UserAccount owner = store.findUserById(req.ownerUserId);
        if (owner == null) {
            throw new AppException(400, "责任人不存在");
        }
        if (login.role == Role.BRANCH_ADMIN && !login.dept.equals(owner.dept)) {
            throw new AppException(403, "科室管理员只能创建本科室事件");
        }

        req.id = null;
        req.ownerName = owner.name;
        req.ownerUsername = owner.username;
        req.branch = owner.branch;
        req.dept = owner.dept;
        req.occurredAt = req.occurredAt == null ? LocalDate.now() : req.occurredAt;
        req.eventType = StringUtils.hasText(req.eventType) ? req.eventType : (req.scoreDelta >= 0 ? "正面事件" : "负面事件");

        req.categoryId = null;
        req.categoryName = null;
        return store.saveEvent(req);
    }

    private boolean canViewEvent(SessionUser login, EventRecord e) {
        if (login.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (login.role == Role.BRANCH_ADMIN) {
            return login.dept.equals(e.dept);
        }
        if (login.role == Role.DEPT_LEADER) {
            return login.dept.equals(e.dept);
        }
        return login.id.equals(e.ownerUserId);
    }
}
