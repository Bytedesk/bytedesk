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

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import com.bytedesk.core.base.BaseRestServiceWithExport;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.exception.OrganizationI18nExceptions;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

import lombok.AllArgsConstructor;

/**
 * 登录/改密审计日志查询服务（只读）。
 *
 * <p>权限：仅超级管理员。与 {@code BaseSpecification.validateIsSuperUserPermission} 的「静默降级为 false」不同，
 * 这里对非超管<b>直接拒绝</b>（规划 §4.5），避免普通管理员拿到全平台登录记录。</p>
 */
@Service
@AllArgsConstructor
public class LoginLogRestService extends BaseRestServiceWithExport<LoginLogEntity, LoginLogRequest, LoginLogResponse, LoginLogExcel> {

    private final LoginLogRepository loginLogRepository;

    private final AuthService authService;

    @Override
    protected Specification<LoginLogEntity> createSpecification(LoginLogRequest request) {
        return LoginLogSpecification.search(request);
    }

    @Override
    protected Page<LoginLogEntity> executePageQuery(Specification<LoginLogEntity> specification, Pageable pageable) {
        return loginLogRepository.findAll(specification, pageable);
    }

    /**
     * 超级管理员分页查询。入口处统一做权限校验 + 入参规范化。
     */
    @Override
    public Page<LoginLogResponse> queryByOrg(LoginLogRequest request) {
        requireSuperUser();
        request.normalize();
        Pageable pageable = request.getPageable();
        Page<LoginLogEntity> page = executePageQuery(createSpecification(request), pageable);
        boolean mask = !Boolean.FALSE.equals(request.getMask());
        return page.map(entity -> convertToResponse(entity, mask));
    }

    /**
     * 导出用：返回实体分页（同样仅超管）。
     */
    @Override
    public Page<LoginLogEntity> queryByOrgEntity(LoginLogRequest request) {
        requireSuperUser();
        request.normalize();
        return executePageQuery(createSpecification(request), request.getPageable());
    }

    /**
     * 查询单条。
     */
    @Override
    public LoginLogResponse queryByUid(LoginLogRequest request) {
        requireSuperUser();
        Optional<LoginLogEntity> optional = findByUid(request.getUid());
        if (optional.isEmpty()) {
            return null;
        }
        return convertToResponse(optional.get(), !Boolean.FALSE.equals(request.getMask()));
    }

    public Optional<LoginLogEntity> findByUid(String uid) {
        return loginLogRepository.findByUid(uid);
    }

    /**
     * 审计日志只追加，不提供创建 / 更新 / 删除。
     */
    @Override
    public LoginLogResponse create(LoginLogRequest request) {
        throw new UnsupportedOperationException("login log is append-only");
    }

    @Override
    public LoginLogResponse update(LoginLogRequest request) {
        throw new UnsupportedOperationException("login log is append-only");
    }

    @Override
    public void deleteByUid(String uid) {
        throw new UnsupportedOperationException("login log is append-only");
    }

    @Override
    public void delete(LoginLogRequest request) {
        throw new UnsupportedOperationException("login log is append-only");
    }

    @Override
    protected LoginLogEntity doSave(LoginLogEntity entity) {
        return loginLogRepository.save(entity);
    }

    @Override
    public LoginLogEntity handleOptimisticLockingFailureException(ObjectOptimisticLockingFailureException e, LoginLogEntity entity) {
        throw new UnsupportedOperationException("login log is append-only", e);
    }

    /**
     * 转响应；mask=true 时手机号/邮箱脱敏（D4）。
     */
    public LoginLogResponse convertToResponse(LoginLogEntity entity, boolean mask) {
        LoginLogResponse response = convertToResponse(entity);
        if (mask) {
            response.setMobile(LoginLogService.maskMobile(entity.getMobile()));
            response.setEmail(LoginLogService.maskEmail(entity.getEmail()));
            // identifier 可能就是手机号/邮箱，同样脱敏
            response.setIdentifier(maskIdentifier(entity.getIdentifierType(), entity.getIdentifier()));
        }
        return response;
    }

    /** identifier 为手机号/邮箱时脱敏，其它类型原样返回 */
    private static String maskIdentifier(String identifierType, String identifier) {
        LoginLogIdentifierTypeEnum type = LoginLogIdentifierTypeEnum.fromValue(identifierType);
        if (type == null) {
            return identifier;
        }
        return switch (type) {
            case MOBILE -> LoginLogService.maskMobile(identifier);
            case EMAIL -> LoginLogService.maskEmail(identifier);
            default -> identifier;
        };
    }

    @Override
    public LoginLogResponse convertToResponse(LoginLogEntity entity) {
        return LoginLogResponse.builder()
                .uid(entity.getUid())
                .userUid(entity.getUserUid())
                .orgUid(entity.getOrgUid())
                .platform(entity.getPlatform())
                .level(entity.getLevel())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .category(entity.getCategory())
                .method(entity.getMethod())
                .result(entity.getResult())
                .failReason(entity.getFailReason())
                .identifier(entity.getIdentifier())
                .identifierType(entity.getIdentifierType())
                .username(entity.getUsername())
                .nickname(entity.getNickname())
                .mobile(entity.getMobile())
                .email(entity.getEmail())
                .operatorUid(entity.getOperatorUid())
                .ip(entity.getIp())
                .ipLocation(entity.getIpLocation())
                .channel(entity.getChannel())
                .userAgent(entity.getUserAgent())
                .extra(entity.getExtra())
                .build();
    }

    @Override
    public LoginLogExcel convertToExcel(LoginLogEntity entity) {
        LoginLogExcel excel = new LoginLogExcel();
        excel.setCreatedAt(entity.getCreatedAtString());
        excel.setCategory(entity.getCategory());
        excel.setMethod(entity.getMethod());
        excel.setResult(entity.getResult());
        excel.setFailReason(entity.getFailReason());
        // 导出默认脱敏（D4）
        excel.setIdentifier(maskIdentifier(entity.getIdentifierType(), entity.getIdentifier()));
        excel.setUsername(entity.getUsername());
        excel.setNickname(entity.getNickname());
        excel.setMobile(LoginLogService.maskMobile(entity.getMobile()));
        excel.setEmail(LoginLogService.maskEmail(entity.getEmail()));
        excel.setIp(entity.getIp());
        excel.setIpLocation(entity.getIpLocation());
        excel.setChannel(entity.getChannel());
        return excel;
    }

    private void requireSuperUser() {
        UserEntity user = authService.getUser();
        if (user == null) {
            throw new RuntimeException(I18Consts.I18N_LOGIN_REQUIRED);
        }
        if (!user.isSuperUser()) {
            throw OrganizationI18nExceptions.superAdminRequired();
        }
    }
}
