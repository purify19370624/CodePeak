package com.codeleap.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import com.codeleap.common.BizException;
import com.codeleap.user.dto.EmailCodePurpose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 邮箱验证码：限频发送、哈希保存、过期、一次性消费和错误次数限制。 */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final String PREFIX = "codeleap:email-code:";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern CODE = Pattern.compile("^\\d{6}$");
    private static final RedisScript<Long> VERIFY_SCRIPT = new DefaultRedisScript<>(
        "local current = redis.call('GET', KEYS[1]) "
            + "if not current then return 0 end "
            + "if current ~= ARGV[1] then return 0 end "
            + "if current ~= ARGV[2] then "
            + "  local attempts = redis.call('INCR', KEYS[2]) "
            + "  if attempts == 1 then redis.call('EXPIRE', KEYS[2], ARGV[3]) end "
            + "  if attempts >= tonumber(ARGV[4]) then redis.call('DEL', KEYS[1], KEYS[2]) end "
            + "  return -1 "
            + "end "
            + "redis.call('DEL', KEYS[1], KEYS[2]) "
            + "return 1", Long.class);

    private final StringRedisTemplate redisTemplate;
    private final EmailSender emailSender;
    private final boolean redisEnabled;
    private final Duration codeTtl;
    private final Duration resendCooldown;
    private final int maxAttempts;
    private final ConcurrentHashMap<String, LocalCode> localCodes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> localCooldowns = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LocalEmailChangeTicket> localEmailChangeTickets = new ConcurrentHashMap<>();
    private final AtomicBoolean warnedAboutRedis = new AtomicBoolean(false);
    private final AtomicLong redisRetryAfter = new AtomicLong();

    public EmailVerificationService(StringRedisTemplate redisTemplate, EmailSender emailSender,
                                    @Value("${auth.email.redis-enabled:true}") boolean redisEnabled,
                                    @Value("${auth.email.code-ttl:10m}") Duration codeTtl,
                                    @Value("${auth.email.resend-cooldown:60s}") Duration resendCooldown,
                                    @Value("${auth.email.max-attempts:5}") int maxAttempts) {
        this.redisTemplate = redisTemplate;
        this.emailSender = emailSender;
        this.redisEnabled = redisEnabled;
        this.codeTtl = codeTtl.isNegative() || codeTtl.isZero() ? Duration.ofMinutes(10) : codeTtl;
        this.resendCooldown = resendCooldown.isNegative() || resendCooldown.isZero()
            ? Duration.ofSeconds(60) : resendCooldown;
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    public void sendCode(String rawEmail, EmailCodePurpose purpose) {
        String email = normalizeEmail(rawEmail);
        String cooldownKey = cooldownKey(email, purpose);
        if (!claimCooldown(cooldownKey)) {
            throw new BizException(HttpStatus.TOO_MANY_REQUESTS, "验证码发送过于频繁，请稍后再试");
        }
        String code = String.valueOf(100000 + RANDOM.nextInt(900000));
        String salt = randomSalt();
        String record = salt + ":" + digest(salt, email, purpose, code);
        try {
            storeCode(email, purpose, record);
            emailSender.sendVerificationCode(email, code, purpose, codeTtl);
        } catch (RuntimeException e) {
            discardCode(email, purpose);
            releaseCooldown(cooldownKey);
            log.error("Failed to send {} verification email to {}", purpose, email, e);
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "验证码发送失败，请稍后重试");
        }
    }

    public void verifyAndConsume(String rawEmail, EmailCodePurpose purpose, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();
        if (!CODE.matcher(code).matches()) {
            throw invalidCode();
        }
        if (redisReady()) {
            try {
                String codeKey = codeKey(email, purpose);
                String record = redisTemplate.opsForValue().get(codeKey);
                if (record == null) {
                    throw invalidCode();
                }
                String[] parts = record.split(":", 2);
                if (parts.length != 2) {
                    redisTemplate.delete(codeKey);
                    throw invalidCode();
                }
                String expected = parts[0] + ":" + digest(parts[0], email, purpose, code);
                Long result = redisTemplate.execute(VERIFY_SCRIPT, List.of(codeKey, attemptsKey(email, purpose)),
                    record, expected, String.valueOf(codeTtl.toSeconds()), String.valueOf(maxAttempts));
                if (result != null && result == 1L) {
                    return;
                }
                throw invalidCode();
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        verifyLocal(email, purpose, code);
    }

    /** 原邮箱验证码通过后签发短期凭证，后续发送和提交新邮箱验证码都必须携带。 */
    public String issueEmailChangeTicket(Long userId, String rawEmail) {
        if (userId == null) {
            throw new BizException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        String email = normalizeEmail(rawEmail);
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        String key = emailChangeTicketKey(ticket);
        String value = emailChangeTicketValue(userId, email);
        if (redisReady()) {
            try {
                redisTemplate.opsForValue().set(key, value, codeTtl);
                return ticket;
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        localEmailChangeTickets.put(key, new LocalEmailChangeTicket(
            value, System.currentTimeMillis() + codeTtl.toMillis()));
        return ticket;
    }

    public void requireEmailChangeTicket(String rawTicket, Long userId, String rawEmail) {
        if (userId == null) {
            throw new BizException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        String email = normalizeEmail(rawEmail);
        String expected = emailChangeTicketValue(userId, email);
        String actual = loadEmailChangeTicket(rawTicket);
        if (actual == null || !MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            throw invalidEmailChangeTicket();
        }
    }

    public void consumeEmailChangeTicket(String rawTicket) {
        String ticket = rawTicket == null ? "" : rawTicket.trim();
        if (ticket.isEmpty() || ticket.length() > 128) {
            return;
        }
        String key = emailChangeTicketKey(ticket);
        localEmailChangeTickets.remove(key);
        if (redisReady()) {
            try {
                redisTemplate.delete(key);
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
    }

    /** Removes verification codes, cooldowns, and email-change tickets owned by a deleted user. */
    public void purgeUser(Long userId, String rawEmail) {
        String email = rawEmail == null ? null : rawEmail.trim().toLowerCase(Locale.ROOT);
        localCodes.keySet().removeIf(key -> email != null && key.endsWith(":" + email));
        localCooldowns.keySet().removeIf(key -> email != null && key.endsWith(":" + email));
        localEmailChangeTickets.entrySet().removeIf(entry ->
            userId != null && entry.getValue().value().startsWith(userId + ":"));
        if (!redisEnabled || redisTemplate == null) {
            return;
        }
        try {
            if (email != null && !email.isBlank()) {
                List<String> emailKeys = new ArrayList<>();
                for (EmailCodePurpose purpose : EmailCodePurpose.values()) {
                    emailKeys.add(codeKey(email, purpose));
                    emailKeys.add(attemptsKey(email, purpose));
                    emailKeys.add(cooldownKey(email, purpose));
                }
                redisTemplate.delete(emailKeys);
            }
            if (userId != null) {
                List<String> tickets = new ArrayList<>();
                try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                        .match(PREFIX + "email-change-ticket:*").count(500).build())) {
                    while (cursor.hasNext()) {
                        String key = cursor.next();
                        String value = redisTemplate.opsForValue().get(key);
                        if (value != null && value.startsWith(userId + ":")) {
                            tickets.add(key);
                        }
                    }
                }
                if (!tickets.isEmpty()) {
                    redisTemplate.delete(tickets);
                }
            }
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public String normalizeEmail(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) {
            throw new BizException("邮箱格式不正确");
        }
        return email;
    }

    private void storeCode(String email, EmailCodePurpose purpose, String record) {
        if (redisReady()) {
            try {
                redisTemplate.opsForValue().set(codeKey(email, purpose), record, codeTtl);
                redisTemplate.delete(attemptsKey(email, purpose));
                return;
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        localCodes.put(codeKey(email, purpose), new LocalCode(record, System.currentTimeMillis() + codeTtl.toMillis(), 0));
    }

    private void verifyLocal(String email, EmailCodePurpose purpose, String code) {
        String key = codeKey(email, purpose);
        synchronized (localCodes) {
            LocalCode current = localCodes.get(key);
            long now = System.currentTimeMillis();
            if (current == null || current.expiresAt() <= now) {
                localCodes.remove(key);
                throw invalidCode();
            }
            String[] parts = current.record().split(":", 2);
            String expected = parts.length == 2 ? parts[0] + ":" + digest(parts[0], email, purpose, code) : "";
            if (!MessageDigest.isEqual(current.record().getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
                int attempts = current.attempts() + 1;
                if (attempts >= maxAttempts) localCodes.remove(key);
                else localCodes.put(key, new LocalCode(current.record(), current.expiresAt(), attempts));
                throw invalidCode();
            }
            localCodes.remove(key);
        }
    }

    private String loadEmailChangeTicket(String rawTicket) {
        String ticket = rawTicket == null ? "" : rawTicket.trim();
        if (ticket.isEmpty() || ticket.length() > 128) {
            return null;
        }
        String key = emailChangeTicketKey(ticket);
        if (redisReady()) {
            try {
                return redisTemplate.opsForValue().get(key);
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        LocalEmailChangeTicket current = localEmailChangeTickets.get(key);
        if (current == null) {
            return null;
        }
        if (current.expiresAt() <= System.currentTimeMillis()) {
            localEmailChangeTickets.remove(key, current);
            return null;
        }
        return current.value();
    }

    private boolean claimCooldown(String key) {
        if (redisReady()) {
            try {
                Boolean claimed = redisTemplate.opsForValue().setIfAbsent(key, "1", resendCooldown);
                if (claimed != null) return claimed;
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        long now = System.currentTimeMillis();
        AtomicBoolean claimed = new AtomicBoolean(false);
        localCooldowns.compute(key, (ignored, current) -> {
            if (current == null || current <= now) {
                claimed.set(true);
                return now + resendCooldown.toMillis();
            }
            return current;
        });
        return claimed.get();
    }

    private void releaseCooldown(String key) {
        localCooldowns.remove(key);
        if (redisReady()) {
            try {
                redisTemplate.delete(key);
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
    }

    private void discardCode(String email, EmailCodePurpose purpose) {
        localCodes.remove(codeKey(email, purpose));
        if (redisReady()) {
            try {
                redisTemplate.delete(List.of(codeKey(email, purpose), attemptsKey(email, purpose)));
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= redisRetryAfter.get();
    }

    private void redisUnavailable(DataAccessException e) {
        redisRetryAfter.set(System.currentTimeMillis() + 30_000);
        if (warnedAboutRedis.compareAndSet(false, true)) {
            log.warn("Redis 验证码存储不可用，临时回退单实例内存：{}", e.getMessage());
        }
    }

    private static String digest(String salt, String email, EmailCodePurpose purpose, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String value = salt + ":" + email + ":" + purpose.name() + ":" + code;
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to create verification code digest", e);
        }
    }

    private static String randomSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return HexFormat.of().formatHex(salt);
    }

    private static String emailChangeTicketValue(Long userId, String email) {
        return userId + ":" + email;
    }

    private static String emailChangeTicketKey(String ticket) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return PREFIX + "email-change-ticket:" + HexFormat.of().formatHex(
                digest.digest(ticket.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to create email change ticket key", e);
        }
    }

    private static String codeKey(String email, EmailCodePurpose purpose) {
        return PREFIX + "code:" + purpose.name().toLowerCase(Locale.ROOT) + ":" + email;
    }

    private static String attemptsKey(String email, EmailCodePurpose purpose) {
        return PREFIX + "attempts:" + purpose.name().toLowerCase(Locale.ROOT) + ":" + email;
    }

    private static String cooldownKey(String email, EmailCodePurpose purpose) {
        return PREFIX + "cooldown:" + purpose.name().toLowerCase(Locale.ROOT) + ":" + email;
    }

    private static BizException invalidCode() {
        return new BizException(HttpStatus.BAD_REQUEST, "验证码无效或已过期");
    }

    private static BizException invalidEmailChangeTicket() {
        return new BizException(HttpStatus.BAD_REQUEST, "邮箱更换验证已失效，请重新验证原邮箱");
    }

    private record LocalCode(String record, long expiresAt, int attempts) {
    }

    private record LocalEmailChangeTicket(String value, long expiresAt) {
    }
}
