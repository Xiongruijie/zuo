package com.zuo.app.model;

import java.time.LocalDateTime;

public class FeedbackRecord {
    public Long id;
    public boolean anonymous;
    public String reporterName;
    public String reporterContact;
    public String content;
    public String branch;
    public LocalDateTime createdAt;
    public String status;
}
