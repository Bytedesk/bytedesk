/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.login_log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import com.bytedesk.core.ip.IpService;
import com.bytedesk.core.rbac.user.UserDetailsImpl;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import lombok.extern.slf4j.Slf4j;

/**
 * LoginLogService / Recorder 单元测试。
 *
 * <p>覆盖规划 §7.1 第 6 条：成功/失败写入、快照字段、截断、审计写库失败不影响主流程、
 * 同一上下文只写一次、敏感字段不进日志。</p>
 */
@Slf4j
class LoginLogServiceTest {

    private LoginLogRepository repository;

    private IpService ipService;

    private UidUtils uidUtils;

    private LoginLogService service;

    @BeforeEach
    void setUp() {
        repository = mock(LoginLogRepository.class);
        ipService = mock(IpService.class);
        uidUtils = mock(UidUtils.class);
        when(uidUtils.getUid()).thenReturn("log-uid-1", "log-uid-2", "log-uid-3");
        when(ipService.getIpLocation("1.2.3.4")).thenReturn("中国|0|广东省|深圳市|电信");
        service = new LoginLogService(repository, ipService, uidUtils);
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("1.2.3.4");
        request.addHeader("User-Agent", "Mozilla/5.0 (test)");
        return request;
    }

    private LoginLogEntity captured() {
        ArgumentCaptor<LoginLogEntity> captor = ArgumentCaptor.forClass(LoginLogEntity.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void success_recordsUserSnapshotAndRequestContext() {
        UserDetailsImpl user = userDetails("user-uid-1", "admin", "管理员", "+8613800000000", "admin@email.com", "org-1", "bytedesk");

        service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, "admin", request())
                .withChannel("WEB_ADMIN")
                .withPlatform("bytedesk")
                .success(user);

        LoginLogEntity saved = captured();
        assertThat(saved.getUid()).isEqualTo("log-uid-1");
        assertThat(saved.getCategory()).isEqualTo("LOGIN");
        assertThat(saved.getMethod()).isEqualTo("USERNAME");
        assertThat(saved.getResult()).isEqualTo("SUCCESS");
        assertThat(saved.getFailReason()).isNull();
        assertThat(saved.getIdentifier()).isEqualTo("admin");
        assertThat(saved.getIdentifierType()).isEqualTo("USERNAME");
        assertThat(saved.getUserUid()).isEqualTo("user-uid-1");
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getNickname()).isEqualTo("管理员");
        assertThat(saved.getMobile()).isEqualTo("+8613800000000");
        assertThat(saved.getEmail()).isEqualTo("admin@email.com");
        assertThat(saved.getOrgUid()).isEqualTo("org-1");
        assertThat(saved.getOperatorUid()).isEqualTo("user-uid-1");
        assertThat(saved.getPlatform()).isEqualTo("bytedesk");
        assertThat(saved.getChannel()).isEqualTo("WEB_ADMIN");
        assertThat(saved.getIp()).isEqualTo("1.2.3.4");
        assertThat(saved.getIpLocation()).isEqualTo("中国|0|广东省|深圳市|电信");
        assertThat(saved.getUserAgent()).isEqualTo("Mozilla/5.0 (test)");
    }

    @Test
    void failure_recordsReasonAndReturnsOriginalResponse() {
        String response = service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, "nobody", request())
                .failure(LoginLogFailReasons.USERNAME_OR_PASSWORD_INCORRECT, () -> "resp");

        assertThat(response).isEqualTo("resp");
        LoginLogEntity saved = captured();
        assertThat(saved.getResult()).isEqualTo("FAILURE");
        assertThat(saved.getFailReason()).isEqualTo("i18n.username.or.password.incorrect");
        assertThat(saved.getIdentifier()).isEqualTo("nobody");
        // 账号不存在时不应有用户快照
        assertThat(saved.getUserUid()).isNull();
    }

    @Test
    void passwordMethods_areCategorizedAsPassword() {
        service.begin(LoginMethodEnum.PASSWORD_RESET, LoginLogIdentifierTypeEnum.EMAIL, "a@b.com", request())
                .failure(LoginLogFailReasons.VERIFY_CODE_INVALID);
        assertThat(captured().getCategory()).isEqualTo("PASSWORD");
    }

    @Test
    void adminReset_recordsTargetUserAndOperator() {
        service.begin(LoginMethodEnum.PASSWORD_ADMIN_RESET, LoginLogIdentifierTypeEnum.USERNAME, "u", request())
                .withOperator(user("op", "admin"))
                .withUser(user("target", "member"))
                .successWithoutUser();

        LoginLogEntity saved = captured();
        assertThat(saved.getCategory()).isEqualTo("PASSWORD");
        // 管理员重置：userUid 是目标用户，operatorUid 是管理员
        assertThat(saved.getUserUid()).isEqualTo("target");
        assertThat(saved.getOperatorUid()).isEqualTo("op");
    }

    @Test
    void adminReset_keepsExplicitOperatorWhenSuccessSnapshotsTargetAgain() {
        service.begin(LoginMethodEnum.PASSWORD_ADMIN_RESET, LoginLogIdentifierTypeEnum.USERNAME, "member", request())
                .withUser(user("target", "member"))
                .withOperator(user("op", "admin"))
                .success(user("target", "member"));

        LoginLogEntity saved = captured();
        assertThat(saved.getUserUid()).isEqualTo("target");
        assertThat(saved.getOperatorUid()).isEqualTo("op");
    }

    @Test
    void truncatesOverlongFieldsToColumnLength() {
        String longIdentifier = "x".repeat(1000);
        String longAgent = "UA".repeat(1000); // 2000 chars

        MockHttpServletRequest request = request();
        request.removeHeader("User-Agent");
        request.addHeader("User-Agent", longAgent);

        service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, longIdentifier, request)
                .failure(LoginLogFailReasons.UNKNOWN);

        LoginLogEntity saved = captured();
        assertThat(saved.getIdentifier()).hasSize(LoginLogService.MAX_IDENTIFIER);
        assertThat(saved.getUserAgent()).hasSize(LoginLogService.MAX_USER_AGENT);
        assertThat(saved.getFailReason()).hasSizeLessThanOrEqualTo(LoginLogService.MAX_FAIL_REASON);
    }

    @Test
    void auditPersistenceFailure_doesNotBreakCaller() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));

        String response = service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, "admin", request())
                .failure(LoginLogFailReasons.UNKNOWN, () -> "still-ok");

        assertThat(response).isEqualTo("still-ok");
        // success 路径同样不抛
        service.begin(LoginMethodEnum.MOBILE, LoginLogIdentifierTypeEnum.MOBILE, "+8613800000000", request())
                .success(user("u1", "m"));
    }
    @Test
    void recorderWritesOnlyOnce() {
        LoginLogService.Recorder recorder = service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, "a", request());
        recorder.failure("first");
        recorder.success(user("u", "a"));

        verify(repository).save(any());
    }

    @Test
    void successWithoutUser_recordsSuccessWithoutSnapshot() {
        service.begin(LoginMethodEnum.ACCESS_TOKEN, LoginLogIdentifierTypeEnum.USERNAME, "admin", request())
                .successWithoutUser();

        LoginLogEntity saved = captured();
        assertThat(saved.getResult()).isEqualTo("SUCCESS");
        assertThat(saved.getUserUid()).isNull();
        assertThat(saved.getMethod()).isEqualTo("ACCESS_TOKEN");
    }

    @Test
    void nullRequest_isTolerated() {
        service.begin(LoginMethodEnum.LDAP, LoginLogIdentifierTypeEnum.LDAP_UID, "cn=jack", null)
                .success(user("u", "jack"));

        LoginLogEntity saved = captured();
        assertThat(saved.getIp()).isNull();
        assertThat(saved.getIpLocation()).isNull();
        assertThat(saved.getUserAgent()).isNull();
        assertThat(saved.getMethod()).isEqualTo("LDAP");
    }

    @Test
    void maskingHelpers_maskMobileAndEmail() {
        assertThat(LoginLogService.maskMobile("+8613800000000")).isEqualTo("+86*******0000");
        assertThat(LoginLogService.maskMobile("138")).isEqualTo("138");
        assertThat(LoginLogService.maskEmail("admin@email.com")).isEqualTo("a***@email.com");
        assertThat(LoginLogService.maskEmail("not-an-email")).isEqualTo("not-an-email");
        assertThat(LoginLogService.maskEmail(null)).isNull();
    }

    @Test
    void warnLogOnPersistenceFailure_doesNotContainSensitiveFields() {
        Logger logger = (Logger) org.slf4j.LoggerFactory.getLogger(LoginLogService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            when(repository.save(any())).thenThrow(new RuntimeException("db down"));
            // identifier 故意放一个"看起来像密码"的值，确认不会被写进日志
            service.begin(LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, "admin", request())
                    .failure("i18n.some.reason");

            List<String> messages = new ArrayList<>();
            for (ILoggingEvent event : appender.list) {
                messages.add(event.getFormattedMessage());
            }
            assertThat(messages).anySatisfy(m -> assertThat(m).contains("failed to persist audit record"));
            assertThat(String.join("\n", messages))
                    .doesNotContain("admin")
                    .doesNotContain("1.2.3.4");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private static UserEntity user(String uid, String username) {
        UserEntity user = new UserEntity();
        user.setUid(uid);
        user.setUsername(username);
        return user;
    }

    /** UserDetailsImpl 没有无参构造器且 build() 依赖静态工具类，单元测试直接 mock */
    private static UserDetailsImpl userDetails(String uid, String username, String nickname, String mobile, String email,
            String orgUid, String platform) {
        UserDetailsImpl user = mock(UserDetailsImpl.class);
        when(user.getUid()).thenReturn(uid);
        when(user.getUsername()).thenReturn(username);
        when(user.getNickname()).thenReturn(nickname);
        when(user.getMobile()).thenReturn(mobile);
        when(user.getEmail()).thenReturn(email);
        when(user.getOrgUid()).thenReturn(orgUid);
        when(user.getPlatform()).thenReturn(platform);
        return user;
    }
}
