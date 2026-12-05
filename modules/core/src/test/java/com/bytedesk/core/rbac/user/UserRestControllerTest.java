package com.bytedesk.core.rbac.user;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.login_log.LoginLogFailReasons;
import com.bytedesk.core.login_log.LoginLogService;
import com.bytedesk.core.push.PushCodeVerificationException;
import com.bytedesk.core.push.PushService;
import com.bytedesk.core.rbac.auth.AuthService;

@ExtendWith(MockitoExtension.class)
class UserRestControllerTest {

    @Mock private UserService userService;
    @Mock private AuthService authService;
    @Mock private PushService pushService;
    @Mock private LoginLogService loginLogService;
    @Mock(answer = Answers.RETURNS_SELF) private LoginLogService.Recorder recorder;
    @InjectMocks private UserRestController controller;

    @Test
    void passwordResetProtectionFailuresAreAuditedAndNeverResetPassword() {
        var request = new MockHttpServletRequest();
        var user = UserEntity.builder().email("user@example.test").build();
        var change = new UserRequest();
        change.setEmail("user@example.test");
        change.setCode("234567");
        when(authService.getUser()).thenReturn(user);
        when(loginLogService.begin(any(), any(), any(), any())).thenReturn(recorder);
        for (long cutoff : new long[] { System.currentTimeMillis(), 0 }) {
            doThrow(new PushCodeVerificationException(cutoff)).when(pushService)
                    .validateCode("user@example.test", "234567", request);
            assertThrows(PushCodeVerificationException.class, () -> controller.resetPassword(change, request));
            verify(recorder).failure(cutoff == 0 ? I18Consts.I18N_EXTERNAL_SERVICE_TEMPORARILY_UNAVAILABLE
                    : LoginLogFailReasons.ACCOUNT_LOCKED);
        }
        verify(userService, never()).resetPassword(any(), any());
    }
}
