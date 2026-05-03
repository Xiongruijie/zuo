package com.zuo.app.service;

import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import com.zuo.app.model.SessionUser;
import com.zuo.app.model.UserAccount;
import com.zuo.app.platform.service.PlatformStore;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AccessService {

    public static final String SESSION_KEY = "LOGIN_USER";
    private final PlatformStore platformStore;

    public AccessService(PlatformStore platformStore) {
        this.platformStore = platformStore;
    }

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
        if (viewer == null || target == null) {
            return false;
        }
        if (viewer.id != null && viewer.id.equals(target.id)) {
            return true;
        }

        Boolean viewerManagerFlag = StringUtils.hasText(viewer.username)
                ? platformStore.resolveManagerFlagByUsername(viewer.username)
                : null;
        if (viewerManagerFlag != null) {
            if (!StringUtils.hasText(target.username)) {
                return false;
            }
            if (isManagerSubject(target)) {
                return platformStore.canManageManagerQuantByUsername(viewer.username);
            }
            return platformStore.canManageStaffByUsername(viewer.username, target.username);
        }

        if (viewer.role == Role.ROOT_ADMIN) {
            return true;
        }
        if (viewer.role == Role.BRANCH_ADMIN || viewer.role == Role.DEPT_LEADER) {
            return canManageUser(viewer, target);
        }
        return false;
    }

    public boolean canManageUser(SessionUser viewer, UserAccount target) {
        if (viewer == null || target == null) {
            return false;
        }

        Boolean viewerManagerFlag = StringUtils.hasText(viewer.username)
                ? platformStore.resolveManagerFlagByUsername(viewer.username)
                : null;
        if (viewerManagerFlag != null) {
            if (!StringUtils.hasText(target.username)) {
                return false;
            }
            if (isManagerSubject(target)) {
                return platformStore.canManageManagerQuantByUsername(viewer.username);
            }
            return platformStore.canManageStaffByUsername(viewer.username, target.username);
        }

        if (viewer.role == Role.ROOT_ADMIN) {
            return target.role != Role.ROOT_ADMIN;
        }
        if (viewer.role != Role.BRANCH_ADMIN && viewer.role != Role.DEPT_LEADER) {
            return false;
        }

        if (StringUtils.hasText(viewer.username) && StringUtils.hasText(target.username)
                && platformStore.canManageStaffByUsername(viewer.username, target.username)) {
            return true;
        }

        return viewer.dept != null
                && viewer.dept.equals(target.dept)
                && !isManagerSubject(target)
                && target.role == Role.STAFF;
    }

    public boolean isManagerSubject(UserAccount user) {
        if (user == null) {
            return false;
        }
        Boolean platformManager = platformStore.resolveManagerFlagByUsername(user.username);
        if (platformManager != null) {
            return platformManager;
        }
        return user.role == Role.BRANCH_ADMIN || user.role == Role.DEPT_LEADER || user.role == Role.ROOT_ADMIN;
    }

    public boolean canManageManagerQuant(SessionUser viewer) {
        if (viewer == null) {
            return false;
        }
        if (StringUtils.hasText(viewer.username) && platformStore.canManageManagerQuantByUsername(viewer.username)) {
            return true;
        }
        return viewer.role == Role.ROOT_ADMIN;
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
