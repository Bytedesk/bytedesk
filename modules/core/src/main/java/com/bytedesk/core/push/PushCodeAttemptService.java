package com.bytedesk.core.push;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import com.bytedesk.core.constant.RedisConsts;
import com.bytedesk.core.utils.CountryCodeUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class PushCodeAttemptService {

    static final int MAX_ATTEMPTS = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration RETENTION = Duration.ofHours(1);
    private static final DefaultRedisScript<Long> RESERVE = script("redis/push-code-reserve.lua");
    private static final DefaultRedisScript<Long> COMPLETE = script("redis/push-code-complete.lua");

    private final StringRedisTemplate redis;

    private static DefaultRedisScript<Long> script(String path) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(path));
        script.setResultType(Long.class);
        return script;
    }

    public String reserve(String receiver, String country) {
        String key = key(receiver, country);
        check(execute(RESERVE, key, Integer.toString(MAX_ATTEMPTS),
                Long.toString(WINDOW.toMillis()), Long.toString(RETENTION.toMillis())));
        return key;
    }

    public boolean complete(String key, PushEntity candidate) {
        boolean eligible = false;
        long created = 0;
        long expires = 0;
        if (candidate != null && !candidate.isDeleted() && Boolean.TRUE.equals(candidate.getSendSuccess())
                && candidate.getCreatedAt() != null && candidate.getUpdatedAt() != null) {
            eligible = true;
            created = candidate.getCreatedAt().toInstant().toEpochMilli();
            expires = candidate.getUpdatedAt().toInstant().toEpochMilli()
                    + PushExpireCacheService.getExpireTtlMillis(candidate.getType());
        }
        long result = execute(COMPLETE, key, eligible ? "1" : "0",
                Long.toString(created), Long.toString(expires), Integer.toString(MAX_ATTEMPTS),
                Long.toString(WINDOW.toMillis()), Long.toString(RETENTION.toMillis()));
        check(result);
        return result == 1;
    }

    // Budgets are shared across platforms/channels because the existing codes are not platform-scoped.
    static String key(String receiver, String country) {
        Assert.hasText(receiver, "Receiver cannot be empty");
        String identity;
        if (country == null) {
            identity = "email:" + receiver.trim().toLowerCase(Locale.ROOT);
        } else {
            String normalized = CountryCodeUtils.normalize(country);
            Assert.isTrue(normalized.matches("\\+?\\d{1,4}"), "Invalid country code");
            identity = "mobile:" + new BigInteger(normalized) + ":" + receiver.trim();
        }
        try {
            return RedisConsts.PUSH_CODE_ATTEMPT_PREFIX + HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private long execute(DefaultRedisScript<Long> script, String key, String... args) {
        try {
            Long result = redis.execute(script, List.of(key), (Object[]) args);
            if (result == null) {
                log.error("Verification protection returned no result");
                throw new PushCodeVerificationException(0);
            }
            return result;
        } catch (DataAccessException e) {
            log.error("Verification protection unavailable: {}", e.getClass().getSimpleName());
            throw new PushCodeVerificationException(0);
        }
    }

    private void check(long result) {
        if (result == -1) {
            log.error("Verification reservation expired before completion");
            throw new PushCodeVerificationException(0);
        }
        if (result < -1) {
            throw new PushCodeVerificationException(-result);
        }
    }
}
