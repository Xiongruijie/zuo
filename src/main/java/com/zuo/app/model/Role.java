package com.zuo.app.model;

public enum Role {
    ROOT_ADMIN("Root Admin"),
    BRANCH_ADMIN("Branch Admin"),
    DEPT_LEADER("Dept Leader"),
    STAFF("Staff");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}