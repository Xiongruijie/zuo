package com.zuo.app.model;

public class SessionUser {
    public Long id;
    public String username;
    public String name;
    public Role role;
    public String branch;
    public String dept;

    public SessionUser() {
    }

    public SessionUser(Long id, String username, String name, Role role, String branch, String dept) {
        this.id = id;
        this.username = username;
        this.name = name;
        this.role = role;
        this.branch = branch;
        this.dept = dept;
    }
}
