package com.bytedesk.core.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@EnabledIfEnvironmentVariable(named = "BYTEDESK_TEST_REDIS_PORT", matches = "\\d+")
class PushCodeAttemptRedisTest {

    private LettuceConnectionFactory connections;
    private StringRedisTemplate redis;
    private PushCodeAttemptService service;
    private String receiver;

    @BeforeEach
    void connect() {
        connections = new LettuceConnectionFactory("127.0.0.1",
                Integer.parseInt(System.getenv("BYTEDESK_TEST_REDIS_PORT")));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
        service = new PushCodeAttemptService(redis);
        receiver = UUID.randomUUID() + "@example.test";
    }

    @AfterEach
    void disconnect() {
        redis.delete(PushCodeAttemptService.key(receiver, null));
        connections.destroy();
    }

    @Test
    void fifthFailureLocksOtherInstancesAndOldCodeStaysRevokedAfterUnlock() {
        for (int i = 0; i < 4; i++) {
            assertThat(service.complete(service.reserve(receiver, null), null)).isFalse();
        }
        String key = service.reserve(receiver, null);
        assertThatThrownBy(() -> service.complete(key, null)).isInstanceOf(PushCodeVerificationException.class);
        assertThatThrownBy(() -> new PushCodeAttemptService(redis).reserve(receiver, null))
                .isInstanceOf(PushCodeVerificationException.class);
        assertThat(redis.getExpire(key)).isPositive();

        redis.opsForHash().put(key, "lockedUntil", "0");
        redis.opsForHash().put(key, "windowUntil", "0");
        PushEntity old = candidate();
        old.setCreatedAt(ZonedDateTime.now().minusMinutes(2));
        assertThat(service.complete(service.reserve(receiver, null), old)).isFalse();
        assertThat(service.complete(service.reserve(receiver, null), candidate())).isTrue();
    }

    @Test
    void concurrentReservationsNeverAdmitMoreThanFiveOrAuthorizeAfterLock() throws Exception {
        try (var executor = Executors.newFixedThreadPool(10)) {
            List<Callable<Boolean>> work = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                work.add(() -> {
                    try {
                        new PushCodeAttemptService(redis).reserve(receiver, null);
                        return true;
                    } catch (PushCodeVerificationException e) {
                        assertThat(e.isLocked()).isTrue();
                        return false;
                    }
                });
            }
            int admitted = 0;
            for (var result : executor.invokeAll(work)) {
                if (result.get()) {
                    admitted++;
                }
            }
            assertThat(admitted).isEqualTo(5);
            assertThatThrownBy(() -> service.complete(PushCodeAttemptService.key(receiver, null), candidate()))
                    .isInstanceOf(PushCodeVerificationException.class);
        }
    }

    @Test
    void expiredCodeAndFailedDeliveryAreRejectedWithoutScheduler() {
        PushEntity code = candidate();
        code.setUpdatedAt(ZonedDateTime.now().minusMinutes(16));
        assertThat(service.complete(service.reserve(receiver, null), code)).isFalse();
        code = candidate();
        code.setSendSuccess(false);
        assertThat(service.complete(service.reserve(receiver, null), code)).isFalse();
    }

    private PushEntity candidate() {
        return PushEntity.builder().sendSuccess(true)
                .createdAt(ZonedDateTime.now()).updatedAt(ZonedDateTime.now()).build();
    }
}
