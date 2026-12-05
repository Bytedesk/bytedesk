package com.bytedesk.core.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

class PushCodeAttemptServiceTest {

    @Test
    void identityCannotBeRotatedByCaseWhitespaceOrCountryFormatting() {
        assertThat(PushCodeAttemptService.key(" User@Example.test ", null))
                .isEqualTo(PushCodeAttemptService.key("user@example.test", null));
        assertThat(PushCodeAttemptService.key(" 18888888000 ", "+86"))
                .isEqualTo(PushCodeAttemptService.key("18888888000", "0086"));
        assertThat(PushCodeAttemptService.key("18888888000", "86"))
                .isNotEqualTo(PushCodeAttemptService.key("18888888000", "1"));
    }

    @Test
    void redisFailureIsNotAnAuthenticationBypass() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(), anyList(), any(Object[].class)))
                .thenThrow(new DataAccessResourceFailureException("test failure"));
        assertThatThrownBy(() -> new PushCodeAttemptService(redis).reserve("user@example.test", null))
                .isInstanceOf(PushCodeVerificationException.class)
                .extracting("locked").isEqualTo(false);
    }

}
