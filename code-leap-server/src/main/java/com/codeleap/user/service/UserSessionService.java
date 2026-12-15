package com.codeleap.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import com.codeleap.common.BizException;
import com.codeleap.common.FlexUpdates;
import com.codeleap.security.AuthCacheService;
import com.codeleap.user.entity.UserSession;
import com.codeleap.user.mapper.UserSessionMapper;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 可撤销登录会话。Cookie 中的原始刷新令牌只交给客户端，数据库仅保存 SHA-256 哈希。 */
@Service
public class UserSessionService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final UserSessionMapper sessionMapper;
    private final AuthCacheService authCache;
    private final Duration refreshExpire;

    public UserSessionService(UserSessionMapper sessionMapper, AuthCacheService authCache,
                              @Value("${auth.refresh.expire:30d}") Duration refreshExpire) {
        this.sessionMapper = sessionMapper;
        this.authCache = authCache;
        this.refreshExpire = refreshExpire;
    }

    public CreatedSession create(Long userId, String clientIp, String userAgent) {
        LocalDateTime now = LocalDateTime.now();
        String sessionId = UUID.randomUUID().toString();
        String secret = newSecret();
        UserSession session = new UserSession();
        session.setId(sessionId);
        session.setUserId(userId);
        session.setTokenHash(hash(secret));
        session.setExpiresAt(now.plus(refreshExpire));
        session.setLastUsedAt(now);
        session.setCreateTime(now);
        session.setIpAddress(truncate(clientIp, 64));
        session.setUserAgent(truncate(userAgent, 255));
        sessionMapper.insertSelective(session);
        return new CreatedSession(sessionId, cookieValue(sessionId, secret), session.getExpiresAt());
    }

    public RotatedSession rotate(String cookieValue, String clientIp, String userAgent) {
        SessionToken token = parse(cookieValue);
        LocalDateTime now = LocalDateTime.now();
        UserSession session = token == null ? null : sessionMapper.selectOneById(token.sessionId());
        if (session == null || session.getRevokedAt() != null
            || !session.getExpiresAt().isAfter(now) || !tokenMatches(token.secret(), session.getTokenHash())) {
            throw unauthorized();
        }
        String nextSecret = newSecret();
        LocalDateTime nextExpiresAt = now.plus(refreshExpire);
        UserSession update = FlexUpdates.entity(UserSession.class, changes -> changes
            .set(UserSession::getTokenHash, hash(nextSecret), true)
            .set(UserSession::getExpiresAt, nextExpiresAt, true)
            .set(UserSession::getLastUsedAt, now, true)
            .set(UserSession::getIpAddress, truncate(clientIp, 64), true)
            .set(UserSession::getUserAgent, truncate(userAgent, 255), true));
        int updated = sessionMapper.updateByQuery(update, true, QueryWrapper.create()
            .eq(UserSession::getId, token.sessionId())
            .eq(UserSession::getTokenHash, session.getTokenHash())
            .isNull(UserSession::getRevokedAt)
            .gt(UserSession::getExpiresAt, now));
        if (updated != 1) {
            throw unauthorized();
        }
        return new RotatedSession(token.sessionId(), session.getUserId(),
            cookieValue(token.sessionId(), nextSecret), nextExpiresAt);
    }

    public boolean isActive(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        long count = sessionMapper.selectCountByQuery(QueryWrapper.create()
            .eq(UserSession::getId, sessionId)
            .isNull(UserSession::getRevokedAt)
            .gt(UserSession::getExpiresAt, LocalDateTime.now()));
        return count > 0;
    }

    public void revoke(String cookieValue) {
        SessionToken token = parse(cookieValue);
        if (token == null) {
            return;
        }
        UserSession session = sessionMapper.selectOneById(token.sessionId());
        if (session == null || !tokenMatches(token.secret(), session.getTokenHash())) {
            return;
        }
        UserSession update = FlexUpdates.entity(UserSession.class,
            changes -> changes.set(UserSession::getRevokedAt, LocalDateTime.now(), true));
        sessionMapper.updateByQuery(update, true, QueryWrapper.create()
            .eq(UserSession::getId, token.sessionId())
            .eq(UserSession::getTokenHash, session.getTokenHash())
            .isNull(UserSession::getRevokedAt));
        authCache.evict(token.sessionId());
    }

    public void revokeAllForUser(Long userId) {
        List<String> sessionIds = activeSessionIds(userId);
        UserSession update = FlexUpdates.entity(UserSession.class,
            changes -> changes.set(UserSession::getRevokedAt, LocalDateTime.now(), true));
        sessionMapper.updateByQuery(update, true, QueryWrapper.create()
            .eq(UserSession::getUserId, userId)
            .isNull(UserSession::getRevokedAt));
        afterCommit(() -> authCache.evictAll(sessionIds));
    }

    public void invalidateUserCache(Long userId) {
        List<String> sessionIds = activeSessionIds(userId);
        afterCommit(() -> authCache.evictAll(sessionIds));
    }

    private List<String> activeSessionIds(Long userId) {
        return sessionMapper.selectListByQuery(QueryWrapper.create()
                .eq(UserSession::getUserId, userId)
                .isNull(UserSession::getRevokedAt))
            .stream()
            .map(UserSession::getId)
            .toList();
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    @Scheduled(cron = "0 20 3 * * *")
    void removeExpiredSessions() {
        sessionMapper.deleteByQuery(QueryWrapper.create()
            .lt(UserSession::getExpiresAt, LocalDateTime.now().minusDays(7)));
    }

    public Duration refreshExpire() {
        return refreshExpire;
    }

    private static SessionToken parse(String cookieValue) {
        if (cookieValue == null) {
            return null;
        }
        int separator = cookieValue.indexOf('.');
        if (separator <= 0 || separator != 36 || separator == cookieValue.length() - 1) {
            return null;
        }
        return new SessionToken(cookieValue.substring(0, separator), cookieValue.substring(separator + 1));
    }

    private static String cookieValue(String sessionId, String secret) {
        return sessionId + "." + secret;
    }

    private static String newSecret() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean tokenMatches(String secret, String expectedHash) {
        return MessageDigest.isEqual(hash(secret).getBytes(StandardCharsets.US_ASCII),
            expectedHash.getBytes(StandardCharsets.US_ASCII));
    }

    private static String truncate(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static BizException unauthorized() {
        return new BizException(HttpStatus.UNAUTHORIZED, "登录已过期，请重新登录");
    }

    public record CreatedSession(String sessionId, String refreshCookieValue, LocalDateTime expiresAt) {
    }

    public record RotatedSession(String sessionId, Long userId, String refreshCookieValue,
                                 LocalDateTime expiresAt) {
    }

    private record SessionToken(String sessionId, String secret) {
    }
}
