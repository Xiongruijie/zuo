package com.zuo.app.service;

import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

@Service
public class AccessService {

    public static final String SESSION_KEY = "LOGIN_USER";

    public SessionUser requireLogin(HttpSession session) {
        Object raw = session.getAttribute(SESSION_KEY);
        if (!(raw instanceof SessionUser user)) {
            throw new AppException(401, "please login first");
        }
        return user;
    }

    public void requireAnyRole(SessionUser user, Role... roles) {
        for (Role role : roles) {
            if (user.role == role) {
                return;
            }
        }
        throw new AppException(403, "no permission");
    }

    public boolean canViewUser(SessionUser viewer, UserAccount target) {
        if (viewer.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (viewer.role == Role.BRANCH_ADMIN) {
            return viewer.dept.equals(target.dept);
        }
        if (viewer.role == Role.DEPT_LEADER) {
            return viewer.dept.equals(target.dept);
        }
        return viewer.id.equals(target.id);
    }

    public boolean canAccessBranch(SessionUser viewer, String branch) {
        if (viewer.role == Role.ROOT_ADMIN) {
            return true;
        }
        return viewer.branch.equals(branch);
    }

    public boolean canAccessDept(SessionUser viewer, String dept) {
        if (viewer.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (viewer.role == Role.BRANCH_ADMIN) {
            return viewer.dept.equals(dept);
        }
        if (viewer.role == Role.DEPT_LEADER) {
            return viewer.dept.equals(dept);
        }
        return false;
    }
}