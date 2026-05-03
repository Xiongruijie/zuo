package com.zuo.app.platform.model;

import java.util.ArrayList;
import java.util.List;

public class PlatformAccountView {
    public Long id;
    public String username;
    public String displayName;
    public String phone;
    public String email;
    public boolean manager;
    public boolean tuanwei;
    public boolean tuangan;
    public boolean enabled;
    public List<PlatformAccountRoleBinding> roleBindings = new ArrayList<>();
}
