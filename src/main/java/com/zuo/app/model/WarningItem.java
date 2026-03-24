package com.zuo.app.model;

import java.time.LocalDateTime;

public class WarningItem {
    public String key;
    public String level;
    public String targetType;
    public Long targetUserId;
    public String targetName;
    public String branch;
    public String dept;
    public Double currentScore;
    public String reason;
    public String status;
    public LocalDateTime generatedAt;
}
