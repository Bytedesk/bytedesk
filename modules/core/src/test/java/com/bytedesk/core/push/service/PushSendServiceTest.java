package com.bytedesk.core.push.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.ZonedDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.ip.IpService;
import com.bytedesk.core.exception.BusinessException;
import com.bytedesk.core.push.PushEntity;
import com.bytedesk.core.push.PushResponse;
import com.bytedesk.core.push.PushRequest;
import com.bytedesk.core.push.PushRestService;
import com.bytedesk.core.push.PushStatusEnum;
import com.bytedesk.core.push.PushFilterService;
import com.bytedesk.core.push.strategy.AuthValidationStrategyFactory;
import com.bytedesk.core.rbac.auth.AuthRequest;
import com.bytedesk.core.rbac.auth.AuthTypeEnum;
import com.bytedesk.core.rbac.user.UserService;
import com.bytedesk.core.sms_push.SmsPushSendService;
import com.bytedesk.core.sms_push.SmsSendResult;

import jakarta.servlet.http.HttpServletRequest;

@ExtendWith(MockitoExtension.class)
class PushSendServiceTest {

    @Mock
    private AuthValidationStrategyFactory strategyFactory;

    @Mock
    private com.bytedesk.core.email_provider.EmailSendService emailSendService;

    @Mock
    private SmsPushSendService smsPushSendService;

    @Mock
    private BytedeskProperties bytedeskProperties;

    @Mock
    private IpService ipService;

    @Mock
    private PushFilterService pushFilterService;

    @Mock
    private PushRestService pushRestService;

    @Mock
    private UserService userService;

    @Mock
    private HttpServletRequest httpServletRequest;

    @InjectMocks
    private PushSendService pushSendService;

    @Test
    void resendRejectsConsumedOrExpiredCodes() {
        PushRequest request = new PushRequest();
        request.setUid("old-code");
        PushEntity code = PushEntity.builder().uid("old-code").type(AuthTypeEnum.MOBILE_LOGIN.name())
                .createdAt(ZonedDateTime.now()).build();
        when(pushRestService.findByUid("old-code")).thenReturn(Optional.of(code));
        for (String state : new String[] { "CONFIRMED", "EXPIRED" }) {
            code.setStatus(state);
            assertThrows(BusinessException.class, () -> pushSendService.resend(request));
        }
        code.setStatus("PENDING");
        code.setCreatedAt(ZonedDateTime.now().minusMinutes(16));
        code.setUpdatedAt(ZonedDateTime.now());
        assertThrows(BusinessException.class, () -> pushSendService.resend(request));
        verifyNoInteractions(emailSendService, smsPushSendService);
        verify(pushRestService, never()).save(any());
    }

    @Test
    void resendAllowsPendingCodeWithinOriginalLifetime() {
        PushRequest request = new PushRequest();
        request.setUid("fresh-code");
        PushEntity code = PushEntity.builder().uid("fresh-code").type(AuthTypeEnum.MOBILE_LOGIN.name())
                .receiver("18888888000").country("86").content("234567")
                .createdAt(ZonedDateTime.now().minusMinutes(1)).build();
        when(pushRestService.findByUid("fresh-code")).thenReturn(Optional.of(code));
        when(smsPushSendService.sendSmsWithResult("18888888000", "86", "234567",
                AuthTypeEnum.MOBILE_LOGIN.name(), null)).thenReturn(SmsSendResult.success());
        when(pushRestService.save(code)).thenReturn(code);
        PushResponse response = new PushResponse();
        when(pushRestService.convertToResponse(code)).thenReturn(response);
        assertSame(response, pushSendService.resend(request));
        assertEquals("PENDING", code.getStatus());
        assertTrue(code.getSendSuccess());
    }

    @Test
    void shouldReturnFailureAndPersistErrorWhenSmsSendFails() {
        AuthRequest authRequest = buildMobileLoginRequest();
        when(httpServletRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(pushFilterService.canSendCode("127.0.0.1")).thenReturn(true);
        when(pushRestService.existsByStatusAndTypeAndReceiver(PushStatusEnum.PENDING.name(), AuthTypeEnum.MOBILE_LOGIN.name(), "13311156272"))
                .thenReturn(false);
        when(bytedeskProperties.isValidateCodeEnabled()).thenReturn(true);
        when(bytedeskProperties.isInWhitelist("13311156272")).thenReturn(false);
        when(bytedeskProperties.isAdminIdentifier("13311156272")).thenReturn(false);
        when(userService.getSuper()).thenReturn(Optional.empty());
        when(ipService.getIpLocation("127.0.0.1")).thenReturn("local");
        when(smsPushSendService.sendSmsWithResult(eq("13311156272"), eq("86"), any(String.class),
                eq(AuthTypeEnum.MOBILE_LOGIN.name()), eq(httpServletRequest)))
                .thenReturn(SmsSendResult.failure(SmsSendResult.SendCodeErrorType.SEND_FAILED, "短信服务不可用"));

        PushSendResult result = pushSendService.sendCode(authRequest, httpServletRequest);

        assertFalse(result.isSuccess());
        assertEquals("短信服务不可用", result.getErrorMessage());

        ArgumentCaptor<PushRequest> pushRequestCaptor = ArgumentCaptor.forClass(PushRequest.class);
        verify(pushRestService).create(pushRequestCaptor.capture());
        PushRequest savedRequest = pushRequestCaptor.getValue();
        assertEquals(Boolean.FALSE, savedRequest.getSendSuccess());
        assertEquals("短信服务不可用", savedRequest.getSendMessage());
        assertEquals(PushStatusEnum.ERROR.name(), savedRequest.getStatus());
        assertNotNull(savedRequest.getContent());
        verify(pushFilterService, never()).updateIpLastSentTime("127.0.0.1");
    }

    @Test
    void shouldUpdateIpLimitOnlyWhenSmsSendSucceeds() {
        AuthRequest authRequest = buildMobileLoginRequest();
        when(httpServletRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(pushFilterService.canSendCode("127.0.0.1")).thenReturn(true);
        when(pushRestService.existsByStatusAndTypeAndReceiver(PushStatusEnum.PENDING.name(), AuthTypeEnum.MOBILE_LOGIN.name(), "13311156272"))
                .thenReturn(false);
        when(bytedeskProperties.isValidateCodeEnabled()).thenReturn(true);
        when(bytedeskProperties.isInWhitelist("13311156272")).thenReturn(false);
        when(bytedeskProperties.isAdminIdentifier("13311156272")).thenReturn(false);
        when(userService.getSuper()).thenReturn(Optional.empty());
        when(ipService.getIpLocation("127.0.0.1")).thenReturn("local");
        when(smsPushSendService.sendSmsWithResult(eq("13311156272"), eq("86"), any(String.class),
                eq(AuthTypeEnum.MOBILE_LOGIN.name()), eq(httpServletRequest)))
                .thenReturn(SmsSendResult.success());

        PushSendResult result = pushSendService.sendCode(authRequest, httpServletRequest);

        assertTrue(result.isSuccess());
        verify(pushFilterService).updateIpLastSentTime("127.0.0.1");
    }

    @Test
    void whitelistReceiverUsesConfiguredCodeWhenSwitchEnabled() {
        AuthRequest authRequest = buildMobileLoginRequest();
        when(httpServletRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(pushFilterService.canSendCode("127.0.0.1")).thenReturn(true);
        when(pushRestService.existsByStatusAndTypeAndReceiver(PushStatusEnum.PENDING.name(), AuthTypeEnum.MOBILE_LOGIN.name(), "13311156272"))
                .thenReturn(false);
        when(bytedeskProperties.isValidateCodeEnabled()).thenReturn(true);
        when(bytedeskProperties.isInWhitelist("13311156272")).thenReturn(true);
        when(bytedeskProperties.getValidateCode()).thenReturn("123456");
        when(ipService.getIpLocation("127.0.0.1")).thenReturn("local");
        when(smsPushSendService.sendSmsWithResult(eq("13311156272"), eq("86"), eq("123456"),
                eq(AuthTypeEnum.MOBILE_LOGIN.name()), eq(httpServletRequest)))
                .thenReturn(SmsSendResult.success());

        PushSendResult result = pushSendService.sendCode(authRequest, httpServletRequest);

        assertTrue(result.isSuccess());
        ArgumentCaptor<PushRequest> captor = ArgumentCaptor.forClass(PushRequest.class);
        verify(pushRestService).create(captor.capture());
        assertEquals("123456", captor.getValue().getContent());
    }

    @Test
    void whitelistReceiverUsesRandomCodeWhenSwitchDisabled() {
        AuthRequest authRequest = buildMobileLoginRequest();
        when(httpServletRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(pushFilterService.canSendCode("127.0.0.1")).thenReturn(true);
        when(pushRestService.existsByStatusAndTypeAndReceiver(PushStatusEnum.PENDING.name(), AuthTypeEnum.MOBILE_LOGIN.name(), "13311156272"))
                .thenReturn(false);
        when(bytedeskProperties.isValidateCodeEnabled()).thenReturn(false);
        when(ipService.getIpLocation("127.0.0.1")).thenReturn("local");
        when(smsPushSendService.sendSmsWithResult(eq("13311156272"), eq("86"), any(String.class),
                eq(AuthTypeEnum.MOBILE_LOGIN.name()), eq(httpServletRequest)))
                .thenReturn(SmsSendResult.success());

        PushSendResult result = pushSendService.sendCode(authRequest, httpServletRequest);

        assertTrue(result.isSuccess());
        ArgumentCaptor<PushRequest> captor = ArgumentCaptor.forClass(PushRequest.class);
        verify(pushRestService).create(captor.capture());
        String content = captor.getValue().getContent();
        assertTrue(content.matches("\\d{6}"), "expected a random 6-digit code but got: " + content);
        verify(bytedeskProperties, never()).getValidateCode();
        verify(bytedeskProperties, never()).isInWhitelist(any());
        verify(bytedeskProperties, never()).isAdminIdentifier(any());
        verifyNoInteractions(userService);
    }

    private AuthRequest buildMobileLoginRequest() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setType(AuthTypeEnum.MOBILE_LOGIN.name());
        authRequest.setPlatform("BYTEDESK");
        authRequest.setMobile("13311156272");
        authRequest.setCountry("86");
        return authRequest;
    }
}