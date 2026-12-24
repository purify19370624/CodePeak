package com.codeleap.user.dto;

public enum EmailCodePurpose {
    REGISTER("注册账号"),
    LOGIN("邮箱登录"),
    RESET_PASSWORD("重置密码"),
    CHANGE_PASSWORD("修改密码"),
    CHANGE_EMAIL("更换邮箱");

    private final String description;

    EmailCodePurpose(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
