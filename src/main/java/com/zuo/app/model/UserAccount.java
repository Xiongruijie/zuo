package com.zuo.app.model;

public class UserAccount {
    public Long id;
    public String username;
    public String password;
    public String name;
    public Role role;
    public String branch;
    public String dept;
    public boolean enabled = true;

    public SessionUser toSessionUser() {
        return new SessionUser(id, username, name, role, branch, dept);
    }
}
