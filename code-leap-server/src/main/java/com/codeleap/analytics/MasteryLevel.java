package com.codeleap.analytics;

public enum MasteryLevel {
    WEAK("薄弱"),
    NEEDS_IMPROVEMENT("待提升"),
    BASIC("基本掌握"),
    PROFICIENT("掌握良好"),
    INSUFFICIENT("样本不足");

    private final String label;

    MasteryLevel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
