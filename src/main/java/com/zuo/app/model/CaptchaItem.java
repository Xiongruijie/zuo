package com.zuo.app.model;

import java.time.LocalDateTime;

public class CaptchaItem {
    public String id;
    public String code;
    public String challenge;
    public LocalDateTime expireAt;
}
