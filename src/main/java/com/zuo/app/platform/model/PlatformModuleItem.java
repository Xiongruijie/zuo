package com.zuo.app.platform.model;

public class PlatformModuleItem {
    public String code;
    public String name;
    public String description;
    public String entryPath;
    public String icon;
    public String stage;
    public boolean enabled = true;
    public boolean disabled = false;
    public boolean comingSoon = false;

    public static PlatformModuleItem of(
            String code,
            String name,
            String description,
            String entryPath,
            String icon,
            String stage
    ) {
        PlatformModuleItem item = new PlatformModuleItem();
        item.code = code;
        item.name = name;
        item.description = description;
        item.entryPath = entryPath;
        item.icon = icon;
        item.stage = stage;
        return item;
    }
}
