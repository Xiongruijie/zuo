package com.zuo.app.controller;

import com.zuo.app.model.ApiResponse;
import com.zuo.app.model.AppException;
import com.zuo.app.model.CategoryItem;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.service.AccessService;
import com.zuo.app.service.InMemoryStore;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final InMemoryStore store;
    private final AccessService access;

    public CategoryController(InMemoryStore store, AccessService access) {
        this.store = store;
        this.access = access;
    }

    @GetMapping
    public ApiResponse<List<CategoryItem>> list(HttpSession session) {
        access.requireLogin(session);
        return ApiResponse.ok(store.listCategories());
    }

    @PostMapping
    public ApiResponse<CategoryItem> create(@RequestBody CategoryItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);
        if (!StringUtils.hasText(req.name)) {
            throw new AppException(400, "分类名称不能为空");
        }
        req.id = null;
        if (req.parentId == null) {
            req.parentId = 0L;
        }
        CategoryItem saved = store.saveCategory(req);
        return ApiResponse.ok("创建成功", saved);
    }

    @PutMapping("/{id}")
    public ApiResponse<CategoryItem> update(@PathVariable Long id, @RequestBody CategoryItem req, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        CategoryItem item = store.findCategoryById(id);
        if (item == null) {
            throw new AppException(404, "分类不存在");
        }
        if (StringUtils.hasText(req.name)) {
            item.name = req.name;
        }
        if (req.parentId != null) {
            item.parentId = req.parentId;
        }
        item.enabled = req.enabled;
        item.sort = req.sort;
        store.saveCategory(item);
        return ApiResponse.ok("更新成功", item);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(@PathVariable Long id, HttpSession session) {
        SessionUser login = access.requireLogin(session);
        access.requireAnyRole(login, Role.ROOT_ADMIN, Role.BRANCH_ADMIN);

        if (store.hasEventByCategoryId(id)) {
            throw new AppException(400, "该分类已被事件引用，无法删除");
        }
        if (store.hasChildCategory(id)) {
            throw new AppException(400, "该分类存在子分类，无法删除");
        }

        CategoryItem item = store.findCategoryById(id);
        if (item == null) {
            throw new AppException(404, "分类不存在");
        }

        store.deleteCategory(id);
        return ApiResponse.ok("删除成功", null);
    }
}
