package com.codeleap.support;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.codeleap.user.dto.EmailCodePurpose;
import com.codeleap.user.service.EmailSender;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test")
public class CapturingEmailSender implements EmailSender {

    private final Map<String, SentCode> codes = new ConcurrentHashMap<>();

    @Override
    public void sendVerificationCode(String email, String code, EmailCodePurpose purpose, Duration expiresIn) {
        codes.put(key(email, purpose), new SentCode(code, expiresIn));
    }

    public String lastCode(String email, EmailCodePurpose purpose) {
        SentCode sent = codes.get(key(email, purpose));
        if (sent == null) {
            throw new AssertionError("No verification code was sent for " + email + " / " + purpose);
        }
        return sent.code();
    }

    public void clear() {
        codes.clear();
    }

    private static String key(String email, EmailCodePurpose purpose) {
        return purpose.name() + ":" + email.trim().toLowerCase(Locale.ROOT);
    }

    private record SentCode(String code, Duration expiresIn) {
    }
}
