package com.bytedesk.core.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.ZonedDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import com.bytedesk.core.push.service.PushSendService;

@ExtendWith(MockitoExtension.class)
class PushServiceTest {

    @Mock private PushRepository repository;
    @Mock private PushFilterService filter;
    @Mock private PushSendService sender;
    @Mock private PushExpireCacheService expiry;
    @Mock private PushCodeAttemptService attempts;
    @InjectMocks private PushService service;

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private PushEntity push;

    @BeforeEach
    void setUp() {
        push = PushEntity.builder().id(1L).uid("code-uid").receiver("user@example.test")
                .sendSuccess(true).createdAt(ZonedDateTime.now().minusMinutes(1))
                .updatedAt(ZonedDateTime.now().minusMinutes(1)).build();
    }

    @Test
    void lockedIdentityDoesNotQueryCodesAndRevokesEarlierCodes() {
        when(attempts.reserve("user@example.test", null))
                .thenThrow(new PushCodeVerificationException(System.currentTimeMillis()));

        assertThatThrownBy(() -> service.validateCode("user@example.test", "234567", request))
                .isInstanceOf(PushCodeVerificationException.class);
        verify(repository).revokeEmailCodes(eq("user@example.test"), any());
        verify(repository, never()).findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(any(), any(), any());
        verifyNoInteractions(filter, expiry);
    }

    @Test
    void failedRevocationIsReportedAsDependencyFailure() {
        when(attempts.reserve("user@example.test", null))
                .thenThrow(new PushCodeVerificationException(System.currentTimeMillis()));
        when(repository.revokeEmailCodes(eq("user@example.test"), any()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("test unavailable"));

        assertThatThrownBy(() -> service.validateCode("user@example.test", "234567", request))
                .isInstanceOfSatisfying(PushCodeVerificationException.class,
                        error -> assertThat(error.isLocked()).isFalse());
        verifyNoInteractions(filter, expiry);
    }

    @Test
    void wrongCodeConsumesBudgetWithoutConfirmingAnything() {
        when(attempts.reserve("user@example.test", null)).thenReturn("key");
        when(repository.findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(
                "PENDING", "user@example.test", "234567")).thenReturn(Optional.empty());
        when(attempts.complete("key", null)).thenReturn(false);

        assertThat(service.validateCode("user@example.test", "234567", request)).isFalse();
        verify(repository, never()).consumeCode(anyLong(), anyInt(), any(), any());
    }

    @Test
    void correctCodeRequiresAtomicDatabaseConsumption() {
        candidate();
        when(attempts.complete("key", push)).thenReturn(true);
        when(repository.consumeCode(eq(1L), eq(0), any(), any())).thenReturn(1);

        assertThat(service.validateCode("user@example.test", "234567", request)).isTrue();
        verify(expiry).remove("code-uid");
        verify(filter).removeIpLastSentTime(any());
    }

    @Test
    void losingConcurrentConsumptionCannotAuthenticateOrClearLimits() {
        candidate();
        when(attempts.complete("key", push)).thenReturn(true);
        when(repository.consumeCode(eq(1L), eq(0), any(), any())).thenReturn(0);

        assertThat(service.validateCode("user@example.test", "234567", request)).isFalse();
        verifyNoInteractions(expiry, filter);
    }

    @Test
    void expiredOrFailedSendCannotBeConsumed() {
        candidate();
        when(attempts.complete("key", push)).thenReturn(false);

        assertThat(service.validateCode("user@example.test", "234567", request)).isFalse();
        verify(repository, never()).consumeCode(anyLong(), anyInt(), any(), any());
    }

    private void candidate() {
        when(attempts.reserve("user@example.test", null)).thenReturn("key");
        when(repository.findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(
                "PENDING", "user@example.test", "234567")).thenReturn(Optional.of(push));
    }
}
