package com.zuo.app.platform.dto;

import java.util.ArrayList;
import java.util.List;

public class PlatformAccountUpsertRequest {
    public String username;
    public String password;
    public String displayName;
    public String phone;
    public String email;
    public Boolean manager;
    public Boolean tuanwei;
    public Boolean tuangan;
    public Boolean enabled;
    public List<PlatformAccountRoleInput> roleBindings = new ArrayList<>();
}
