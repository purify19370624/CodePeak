package com.codeleap.user.service;

import java.time.Duration;

import com.codeleap.user.dto.EmailCodePurpose;

public interface EmailSender {

    void sendVerificationCode(String email, String code, EmailCodePurpose purpose, Duration expiresIn);
}
