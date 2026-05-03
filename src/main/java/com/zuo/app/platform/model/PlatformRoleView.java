package com.zuo.app.platform.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PlatformRoleView {
    public Long id;
    public String code;
    public String name;
    public String description;
    public boolean enabled;
    public boolean builtin;
    public Map<String, String> attributes = new HashMap<>();
    public List<PlatformRoleScope> scopes = new ArrayList<>();
}
