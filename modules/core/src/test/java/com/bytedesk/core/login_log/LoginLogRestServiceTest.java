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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.bytedesk.core.exception.ForbiddenException;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

/**
 * LoginLogRestService 查询层测试：仅超管可读、脱敏开关、入参规范化、只追加。
 */
class LoginLogRestServiceTest {

    private LoginLogRepository repository;

    private AuthService authService;

    private LoginLogRestService service;

    @BeforeEach
    void setUp() {
        repository = mock(LoginLogRepository.class);
        authService = mock(AuthService.class);
        service = new LoginLogRestService(repository, authService);
    }

    private static UserEntity user(boolean superUser) {
        UserEntity user = new UserEntity();
        user.setUid("admin-uid");
        user.setUsername("admin");
        user.setSuperUser(superUser);
        return user;
    }

    private static LoginLogEntity sample() {
        return LoginLogEntity.builder()
                .uid("log-1")
                .category("LOGIN")
                .method("MOBILE")
                .result("FAILURE")
                .failReason("i18n.auth.captcha.validate.failed")
                .identifier("+8613800000000")
                .identifierType("MOBILE")
                .mobile("+8613800000000")
                .email("admin@email.com")
                .username("admin")
                .nickname("管理员")
                .ip("1.2.3.4")
                .ipLocation("深圳市")
                .extra("{}")
                .build();
    }

    @SuppressWarnings("unchecked")
    private static Specification<LoginLogEntity> anySpecification() {
        return any(Specification.class);
    }

    private void stubPage(LoginLogEntity entity) {
        when(repository.findAll(anySpecification(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entity), PageRequest.of(0, 10), 1));
    }

    @Test
    void queryByOrg_rejectsNonSuperUser() {
        when(authService.getUser()).thenReturn(user(false));

        assertThatThrownBy(() -> service.queryByOrg(new LoginLogRequest()))
                .isInstanceOf(ForbiddenException.class);
        verify(repository, never()).findAll(anySpecification(), any(Pageable.class));
    }

    @Test
    void queryByOrg_rejectsAnonymous() {
        when(authService.getUser()).thenReturn(null);

        assertThatThrownBy(() -> service.queryByOrg(new LoginLogRequest()))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("login");
    }

    @Test
    void queryByOrg_masksMobileAndEmailByDefault() {
        when(authService.getUser()).thenReturn(user(true));
        stubPage(sample());

        LoginLogResponse response = service.queryByOrg(new LoginLogRequest()).getContent().get(0);

        assertThat(response.getMobile()).isEqualTo("+86*******0000");
        assertThat(response.getEmail()).isEqualTo("a***@email.com");
        // identifier 为手机号，同样脱敏
        assertThat(response.getIdentifier()).isEqualTo("+86*******0000");
        assertThat(response.getUsername()).isEqualTo("admin");
        assertThat(response.getNickname()).isEqualTo("管理员");
    }

    @Test
    void queryByOrg_maskFalseReturnsRawValues() {
        when(authService.getUser()).thenReturn(user(true));
        stubPage(sample());

        LoginLogRequest request = new LoginLogRequest();
        request.setMask(false);
        LoginLogResponse response = service.queryByOrg(request).getContent().get(0);

        assertThat(response.getMobile()).isEqualTo("+8613800000000");
        assertThat(response.getEmail()).isEqualTo("admin@email.com");
        assertThat(response.getIdentifier()).isEqualTo("+8613800000000");
    }

    @Test
    void convertToExcel_alwaysMasksRegardlessOfRequest() {
        LoginLogExcel excel = service.convertToExcel(sample());

        assertThat(excel.getMobile()).isEqualTo("+86*******0000");
        assertThat(excel.getEmail()).isEqualTo("a***@email.com");
        assertThat(excel.getIdentifier()).isEqualTo("+86*******0000");
    }

    @Test
    void normalize_dropsInvalidEnumValuesAndForcesCreatedAtSort() {
        LoginLogRequest request = new LoginLogRequest();
        request.setCategory("not-a-category");
        request.setResult("failure");
        request.setMethod("username");
        request.setIdentifierType("  mobile ");
        request.setSortBy("  ");

        request.normalize();

        assertThat(request.getCategory()).isNull();
        assertThat(request.getResult()).isEqualTo("FAILURE");
        assertThat(request.getMethod()).isEqualTo("USERNAME");
        assertThat(request.getIdentifierType()).isEqualTo("MOBILE");
        assertThat(request.getSortBy()).isEqualTo("createdAt");
        assertThat(request.getMask()).isTrue();
    }

    @Test
    void appendOnly_writeOperationsAreRejected() {
        assertThatThrownBy(() -> service.create(new LoginLogRequest()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> service.update(new LoginLogRequest()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> service.deleteByUid("x"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void convertToResponse_handlesNullIdentifierTypeWithoutNpe() {
        LoginLogEntity entity = sample();
        entity.setIdentifierType(null);
        entity.setIdentifier("plain");

        LoginLogResponse response = service.convertToResponse(entity, true);

        assertThat(response.getIdentifier()).isEqualTo("plain");
        assertThat(service.convertToExcel(entity).getIdentifier()).isEqualTo("plain");
    }
}
