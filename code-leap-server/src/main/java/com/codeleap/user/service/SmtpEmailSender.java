package com.codeleap.user.service;

import java.time.Duration;

import com.codeleap.common.BizException;
import com.codeleap.user.dto.EmailCodePurpose;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@Profile("!test")
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final String host;
    private final String username;

    public SmtpEmailSender(JavaMailSender mailSender,
                           @Value("${spring.mail.host:}") String host,
                           @Value("${spring.mail.username:}") String username) {
        this.mailSender = mailSender;
        this.host = host;
        this.username = username;
    }

    @Override
    public void sendVerificationCode(String email, String code, EmailCodePurpose purpose, Duration expiresIn) {
        if (!StringUtils.hasText(host) || !StringUtils.hasText(username)) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "邮件服务尚未配置");
        }
        long minutes = Math.max(1, expiresIn.toMinutes());
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username.trim());
        message.setTo(email);
        message.setSubject("CodeLeap 邮箱验证码");
        message.setText("您正在进行" + purpose.description() + "，验证码为：" + code
            + "，" + minutes + " 分钟内有效。请勿向他人泄露验证码。如非本人操作，请忽略此邮件。");
        mailSender.send(message);
    }
}
