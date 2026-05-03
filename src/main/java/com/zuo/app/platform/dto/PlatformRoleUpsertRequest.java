package com.zuo.app.platform.dto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PlatformRoleUpsertRequest {
    public String code;
    public String name;
    public String description;
    public Boolean enabled;
    public Map<String, String> attributes = new HashMap<>();
    public List<PlatformRoleScopeInput> scopes = new ArrayList<>();
}
