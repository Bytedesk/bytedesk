package com.bytedesk.core.rbac.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Answers;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.exception.handler.GlobalExceptionHandler;
import com.bytedesk.core.kaptcha.KaptchaRedisService;
import com.bytedesk.core.push.PushService;
import com.bytedesk.core.push.PushCodeVerificationException;
import com.bytedesk.core.login_log.LoginLogService;
import com.bytedesk.core.login_log.LoginLogFailReasons;
import com.bytedesk.core.push.service.PushSendResult;
import com.bytedesk.core.rbac.token.TokenRestService;
import com.bytedesk.core.rbac.user.UserService;
import com.bytedesk.core.utils.JsonResult;

import jakarta.servlet.http.HttpServletRequest;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private UserService userService;

    @Mock
    private AuthService authService;

    @Mock
    private PushService pushService;

    @Mock
    private KaptchaRedisService kaptchaRedisService;

    @Mock
    private TokenRestService tokenRestService;

    @Mock
    private AuthLoginRetryHelper authLoginRetryHelper;

    @Mock
    private BytedeskProperties bytedeskProperties;

    @Mock
    private HttpServletRequest httpServletRequest;

    @Mock
    private LoginLogService loginLogService;

    @Mock(answer = Answers.RETURNS_SELF)
    private LoginLogService.Recorder recorder;

    @InjectMocks
    private AuthController authController;

    @BeforeEach
    void setUpAudit() {
        lenient().when(loginLogService.begin(any(), any(), any(), any())).thenReturn(recorder);
        lenient().doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get())
                .when(recorder).failure(anyString(), org.mockito.ArgumentMatchers.<Supplier<Object>>any());
        lenient().doAnswer(invocation -> invocation.getArgument(1))
                .when(recorder).failure(anyString(), any(ResponseEntity.class));
    }

    @Test
    void mobileLockIsAuditedAndNeverReachesAuthentication() {
        AuthRequest auth = new AuthRequest();
        auth.setMobile("18888888000");
        auth.setCountry("86");
        auth.setCode("234567");
        when(kaptchaRedisService.checkKaptcha(null, null, null)).thenReturn(true);
        when(pushService.validateCode("18888888000", "86", "234567", httpServletRequest))
                .thenThrow(new PushCodeVerificationException(System.currentTimeMillis()));

        assertThrows(PushCodeVerificationException.class,
                () -> authController.loginWithMobileCode(auth, httpServletRequest));
        verify(recorder).failure(LoginLogFailReasons.ACCOUNT_LOCKED);
        org.mockito.Mockito.verifyNoInteractions(userService, authService);
    }

    @Test
    void emailProtectionFailureIsAuditedWithoutMarkingItAsWrongCode() {
        AuthRequest auth = new AuthRequest();
        auth.setEmail("user@example.test");
        auth.setCode("234567");
        when(pushService.validateCode("user@example.test", "234567", httpServletRequest))
                .thenThrow(new PushCodeVerificationException(0));

        assertThrows(PushCodeVerificationException.class,
                () -> authController.loginWithEmailCode(auth, httpServletRequest));
        verify(recorder).failure(I18Consts.I18N_EXTERNAL_SERVICE_TEMPORARILY_UNAVAILABLE);
        org.mockito.Mockito.verifyNoInteractions(userService, authService);
    }

    @Test
    void emailRouteReturnsProtectionStatusAndJsonWithoutAuthenticating() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        for (long cutoff : new long[] { System.currentTimeMillis(), 0 }) {
            when(pushService.validateCode(org.mockito.ArgumentMatchers.eq("user@example.test"),
                    org.mockito.ArgumentMatchers.eq("234567"), any(HttpServletRequest.class)))
                    .thenThrow(new PushCodeVerificationException(cutoff));
            int expected = cutoff == 0 ? 503 : 429;
            mvc.perform(post("/auth/v1/login/email").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"user@example.test\",\"code\":\"234567\"}"))
                    .andExpect(status().is(expected))
                    .andExpect(jsonPath("$.code").value(expected))
                    .andExpect(jsonPath("$.data").value(false));
        }
        org.mockito.Mockito.verifyNoInteractions(userService, authService);
    }

    @Test
    void shouldReturnErrorResponseWhenSendMobileCodeFails() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setMobile("13311156272");
        authRequest.setCountry("86");
        authRequest.setType(AuthTypeEnum.MOBILE_LOGIN.name());
        authRequest.setPlatform("BYTEDESK");
        authRequest.setCaptchaUid("captcha-uid");
        authRequest.setCaptchaCode("1234");

        when(kaptchaRedisService.checkKaptcha("captcha-uid", "1234", null)).thenReturn(true);
        when(pushService.sendCode(authRequest, httpServletRequest))
                .thenReturn(PushSendResult.failure(PushSendResult.SendCodeErrorType.SEND_FAILED, "短信服务不可用"));

        ResponseEntity<?> response = authController.sendMobileCode(authRequest, httpServletRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        JsonResult<?> body = assertInstanceOf(JsonResult.class, response.getBody());
        assertEquals(-2, body.getCode());
        assertEquals("短信服务不可用", body.getMessage());
        assertFalse((Boolean) body.getData());
    }

    @Test
    void shouldRejectLoginWhenPreLoginCheckReturnsLockedResponse() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setUsername("locked-user");
        authRequest.setPassword("correct-password");
        authRequest.setPlatform("BYTEDESK");
        authRequest.setCaptchaUid("captcha-uid");
        authRequest.setCaptchaCode("1234");

        ResponseEntity<?> lockedResponse = ResponseEntity.ok()
                .body(JsonResult.error(I18Consts.I18N_AUTH_ACCOUNT_LOCKED_MINUTES, -1, false));

        when(bytedeskProperties.isDisableIpFilter()).thenReturn(false);
        when(kaptchaRedisService.checkKaptcha("captcha-uid", "1234", null)).thenReturn(true);
        doReturn(lockedResponse).when(authLoginRetryHelper).performPreLoginChecks("locked-user");

        ResponseEntity<?> response = authController.loginWithUsernamePassword(authRequest, httpServletRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        JsonResult<?> body = assertInstanceOf(JsonResult.class, response.getBody());
        assertEquals(-1, body.getCode());
        // 即使密码正确，锁定期间也不得进入密码验证流程
        verify(authService, never()).authenticateWithPlainPassword(authRequest);
        verify(authService, never()).authenticateWithPasswordHash(authRequest);
    }

    @Test
    void shouldProceedToAuthenticationWhenPreLoginChecksPass() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setUsername("normal-user");
        authRequest.setPassword("password");
        authRequest.setPlatform("BYTEDESK");
        authRequest.setCaptchaUid("captcha-uid");
        authRequest.setCaptchaCode("1234");

        when(bytedeskProperties.isDisableIpFilter()).thenReturn(false);
        when(kaptchaRedisService.checkKaptcha("captcha-uid", "1234", null)).thenReturn(true);
        when(authLoginRetryHelper.performPreLoginChecks("normal-user")).thenReturn(null);
        // 认证失败返回null，但重点是验证流程进入了密码验证
        when(authService.authenticateWithPlainPassword(authRequest)).thenReturn(null);
        doReturn(ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_USERNAME_OR_PASSWORD_INCORRECT, -1, false)))
                .when(authLoginRetryHelper).handleLoginFailure("normal-user", I18Consts.I18N_USERNAME_OR_PASSWORD_INCORRECT);

        ResponseEntity<?> response = authController.loginWithUsernamePassword(authRequest, httpServletRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(authService).authenticateWithPlainPassword(authRequest);
    }
}