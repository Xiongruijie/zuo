package com.zuo.app.model;

public class EventRuleItem {
    public Long id;
    public String ruleScope;
    public String eventNature;
    public String dept;
    public String majorCategory;
    public String minorCategory;
    public String sceneText;
    public String indicatorText;
    public String scoreHint;
    public String styleSummaryExample1;
    public String styleSummaryExample2;
    public String styleSummaryExample3;
    public String styleSummaryExample4;
    // Legacy single-value field kept for compatibility with historical payloads.
    public String styleSummaryExample;
    public int sort;
    public boolean enabled = true;
}
