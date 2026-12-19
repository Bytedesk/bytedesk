/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18
 * @Description: bytedesk.com https://github.com/bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.member.invitation;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bytedesk.core.base.BaseRestService;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.email_provider.EmailProviderEntity;
import com.bytedesk.core.email_provider.EmailProviderRepository;
import com.bytedesk.core.email_provider.EmailProviderTypeEnum;
import com.bytedesk.core.email_provider.EmailSendService;
import com.bytedesk.core.email_push.EmailPushSendService;
import com.bytedesk.core.email_push.EmailSendResult;
import com.bytedesk.core.email_template.EmailTemplateEntity;
import com.bytedesk.core.email_template.EmailTemplateInitData;
import com.bytedesk.core.email_template.EmailTemplateRepository;
import com.bytedesk.core.exception.OrgMaxMembersExceededException;
import com.bytedesk.core.member.MemberEntity;
import com.bytedesk.core.member.MemberRepository;
import com.bytedesk.core.member.MemberRestService;
import com.bytedesk.core.member.MemberStatusEnum;
import com.bytedesk.core.rbac.organization.OrganizationEntity;
import com.bytedesk.core.rbac.organization.OrganizationRepository;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.rbac.user.UserResponseContact;
import com.bytedesk.core.rbac.user.UserService;
import com.bytedesk.core.uid.UidUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 成员邀请：链接邀请（可多人使用）+ 邮件邀请（限定邮箱、单次接受）。
 *
 * 安全约束：
 * - token 仅存 SHA-256 hash，明文只在创建/轮换响应中出现一次
 * - 匿名预检 acceptInfo 对无效/过期/撤销统一返回泛化无效结果，有效 EMAIL 邀请只返回脱敏邮箱
 * - accept 只信任认证上下文中的用户，悲观锁 + 唯一约束保证幂等
 * - 邮件发送失败只记录脱敏错误码，不回滚已创建的邀请
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberInvitationRestService
        extends BaseRestService<MemberInvitationEntity, MemberInvitationRequest, MemberInvitationResponse> {

    private static final int DEFAULT_EXPIRE_DAYS = 7;
    private static final int MAX_EXPIRE_HOURS = 90 * 24;
    private static final int MAX_EMAILS_PER_BATCH = 50;
    private static final DateTimeFormatter EMAIL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 邮件发送链路的业务用途（平台邮件配置绑定），复用邮箱注册用途 */
    private static final String EMAIL_PURPOSE = "EMAIL_REGISTER";

    private final MemberInvitationRepository memberInvitationRepository;

    private final MemberInvitationAcceptanceRepository memberInvitationAcceptanceRepository;

    private final OrganizationRepository organizationRepository;

    private final MemberRepository memberRepository;

    private final MemberRestService memberRestService;

    private final UserService userService;

    private final EmailProviderRepository emailProviderRepository;

    private final EmailTemplateRepository emailTemplateRepository;

    private final EmailPushSendService emailPushSendService;

    private final EmailSendService emailSendService;

    private final BytedeskProperties bytedeskProperties;

    private final UidUtils uidUtils;

    // ===================== 查询 =====================

    @Override
    public Page<MemberInvitationResponse> queryByOrg(MemberInvitationRequest request) {
        Pageable pageable = request.getPageable();
        Page<MemberInvitationEntity> page = memberInvitationRepository
                .findAll(MemberInvitationSpecification.search(request, authService), pageable);
        // 列表展示：过期 OPEN 记录按计算后的有效状态展示，不落库
        ZonedDateTime now = ZonedDateTime.now();
        return page.map(entity -> convertToResponse(effectiveState(entity, now)));
    }

    @Override
    public Optional<MemberInvitationEntity> findByUid(String uid) {
        return memberInvitationRepository.findByUid(uid);
    }

    @Override
    public MemberInvitationResponse queryByUid(MemberInvitationRequest request) {
        return findByUid(request.getUid()).map(this::convertToResponse)
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_RESOURCE_NOT_FOUND));
    }

    // ===================== 创建 =====================

    /**
     * 创建链接邀请，返回明文 token（仅此一次）。容量已满时拒绝创建。
     */
    public MemberInvitationResponse createLink(MemberInvitationRequest request) {
        String orgUid = requireCurrentOrgUid();
        enforceOrgAdminOnly("createLink");
        memberRestService.assertMemberCapacityAvailable(orgUid);

        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity entity = newEntity(orgUid, MemberInvitationTypeEnum.LINK, null, request.getNickname(),
                token, resolveExpiresAt(request));
        MemberInvitationEntity saved = save(entity);
        return convertToResponse(saved).setToken(token);
    }

    /**
     * 批量邮件邀请：逐邮箱创建 + 发送，返回每个邮箱结果；部分失败不回滚成功项。
     */
    public List<MemberInvitationEmailResult> createEmail(MemberInvitationRequest request) {
        String orgUid = requireCurrentOrgUid();
        enforceOrgAdminOnly("createEmail");
        Set<String> normalized = normalizeEmails(request.getEmails());
        memberRestService.assertMemberCapacityAvailable(orgUid);

        // 预检：admin 基址或邮件供应商缺失时，整个批次按逐邮箱结果标记 FAILED，不发送不可用链接
        String adminBaseUrl = resolveAdminBaseUrl();
        if (!StringUtils.hasText(adminBaseUrl)) {
            return failAll(normalized, MemberInvitationEmailResult.REASON_ADMIN_URL_NOT_CONFIGURED);
        }
        EmailProviderEntity provider = resolveEmailProvider(orgUid);
        if (provider == null && !isPlatformEmailConfigured()) {
            return failAll(normalized, MemberInvitationEmailResult.REASON_EMAIL_PROVIDER_NOT_CONFIGURED);
        }

        List<MemberInvitationEmailResult> results = new ArrayList<>();
        for (String email : normalized) {
            results.add(createAndSendEmailInvitation(orgUid, email, request.getNickname(), adminBaseUrl, provider));
        }
        return results;
    }

    private Set<String> normalizeEmails(List<String> emails) {
        if (emails == null || emails.isEmpty()) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_MEMBER_INVITATION_EMAILS_REQUIRED);
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : emails) {
            if (StringUtils.hasText(raw)) {
                normalized.add(raw.trim().toLowerCase(Locale.ROOT));
            }
        }
        if (normalized.isEmpty()) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_MEMBER_INVITATION_EMAILS_REQUIRED);
        }
        if (normalized.size() > MAX_EMAILS_PER_BATCH) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_MEMBER_INVITATION_EMAIL_TOO_MANY);
        }
        return normalized;
    }

    private List<MemberInvitationEmailResult> failAll(Set<String> emails, String reason) {
        List<MemberInvitationEmailResult> results = new ArrayList<>();
        for (String email : emails) {
            results.add(MemberInvitationEmailResult.builder()
                    .email(email)
                    .status(MemberInvitationEmailResult.STATUS_FAILED)
                    .reasonCode(reason)
                    .build());
        }
        return results;
    }

    private MemberInvitationEmailResult createAndSendEmailInvitation(String orgUid, String email, String nickname,
            String adminBaseUrl, EmailProviderEntity provider) {
        if (!isValidEmail(email)) {
            return MemberInvitationEmailResult.builder().email(email)
                    .status(MemberInvitationEmailResult.STATUS_FAILED)
                    .reasonCode(MemberInvitationEmailResult.REASON_INVALID_EMAIL).build();
        }
        if (memberRepository.existsByEmailAndOrgUidAndDeletedFalse(email, orgUid)) {
            return MemberInvitationEmailResult.builder().email(email)
                    .status(MemberInvitationEmailResult.STATUS_FAILED)
                    .reasonCode(MemberInvitationEmailResult.REASON_ALREADY_MEMBER).build();
        }
        // 同组织同邮箱仅允许一条待接受（OPEN）的邮件邀请，避免重复轰炸
        if (memberInvitationRepository.countByOrgUidAndEmailIgnoreCaseAndInviteTypeAndStatusAndDeletedFalse(
                orgUid, email, MemberInvitationTypeEnum.EMAIL.name(), MemberInvitationStatusEnum.OPEN.name()) > 0) {
            return MemberInvitationEmailResult.builder().email(email)
                    .status(MemberInvitationEmailResult.STATUS_FAILED)
                    .reasonCode(MemberInvitationEmailResult.REASON_DUPLICATE).build();
        }

        String token = MemberInvitationTokenUtils.generate();
        ZonedDateTime expiresAt = ZonedDateTime.now().plusDays(DEFAULT_EXPIRE_DAYS);
        MemberInvitationEntity saved = save(
                newEntity(orgUid, MemberInvitationTypeEnum.EMAIL, email, nickname, token, expiresAt));

        EmailSendResult sendResult = sendInvitationEmail(saved, adminBaseUrl, provider, token);
        saved.setLastEmailErrorCode(sendResult.isSuccess() ? null : mapEmailErrorCode(sendResult));
        save(saved);

        return MemberInvitationEmailResult.builder()
                .email(email)
                .status(sendResult.isSuccess() ? MemberInvitationEmailResult.STATUS_SENT
                        : MemberInvitationEmailResult.STATUS_CREATED)
                .reasonCode(sendResult.isSuccess() ? null : mapEmailErrorCode(sendResult))
                .invitationUid(saved.getUid())
                .expiresAt(expiresAt)
                .build();
    }

    // ===================== 轮换 / 重发 / 撤销 / 删除 =====================

    /**
     * 轮换 OPEN 邀请的 token，旧链接立即失效；返回新明文 token（仅此一次）。
     */
    @Transactional
    public MemberInvitationResponse rotateLink(MemberInvitationRequest request) {
        enforceOrgAdminOnly("rotateLink");
        MemberInvitationEntity entity = requireOpenInvitationInCurrentOrg(request.getUid());
        String token = MemberInvitationTokenUtils.generate();
        entity.setTokenHash(MemberInvitationTokenUtils.sha256Hex(token));
        save(entity);
        return convertToResponse(entity).setToken(token);
    }

    /**
     * 仅 EMAIL 且 OPEN：先轮换 token（旧邮件链接失效）再重发。
     */
    @Transactional
    public MemberInvitationResponse resend(MemberInvitationRequest request) {
        enforceOrgAdminOnly("resend");
        MemberInvitationEntity entity = requireOpenInvitationInCurrentOrg(request.getUid());
        if (!entity.isEmailType()) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_MEMBER_INVITATION_STATE_INVALID);
        }
        String adminBaseUrl = resolveAdminBaseUrl();
        if (!StringUtils.hasText(adminBaseUrl)) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_ADMIN_URL_NOT_CONFIGURED,
                    I18Consts.I18N_MEMBER_INVITATION_ADMIN_URL_NOT_CONFIGURED);
        }
        EmailProviderEntity provider = resolveEmailProvider(entity.getOrgUid());
        if (provider == null && !isPlatformEmailConfigured()) {
            throw MemberInvitationException.badRequest(
                    MemberInvitationEmailResult.REASON_EMAIL_PROVIDER_NOT_CONFIGURED,
                    I18Consts.I18N_EMAIL_SERVICE_CONFIG_ERROR);
        }
        String token = MemberInvitationTokenUtils.generate();
        entity.setTokenHash(MemberInvitationTokenUtils.sha256Hex(token));
        save(entity);

        EmailSendResult sendResult = sendInvitationEmail(entity, adminBaseUrl, provider, token);
        entity.setLastEmailErrorCode(sendResult.isSuccess() ? null : mapEmailErrorCode(sendResult));
        save(entity);
        return convertToResponse(entity).setToken(token);
    }

    @Transactional
    public MemberInvitationResponse revoke(MemberInvitationRequest request) {
        enforceOrgAdminOnly("revoke");
        MemberInvitationEntity entity = requireOpenInvitationInCurrentOrg(request.getUid());
        entity.setStatus(MemberInvitationStatusEnum.REVOKED.name());
        entity.setRevokedAt(ZonedDateTime.now());
        entity.setRevokedReason(StringUtils.hasText(request.getRevokedReason()) ? request.getRevokedReason() : null);
        return convertToResponse(save(entity));
    }

    @Override
    @Transactional
    public void deleteByUid(String uid) {
        enforceOrgAdminOnly("delete");
        MemberInvitationEntity entity = requireInvitationInCurrentOrg(uid);
        entity.setDeleted(true);
        save(entity);
    }

    @Override
    public void delete(MemberInvitationRequest request) {
        deleteByUid(request.getUid());
    }

    // ===================== 预检 / 接受 =====================

    /**
     * 邀请专用注册分支的校验：token 有效、EMAIL 类型、OPEN 且未过期、目标邮箱与注册邮箱一致。
     * 通过后返回邀请实体（不建立登录态、不创建成员，仅用于注册授权）。
     */
    public MemberInvitationEntity validateInvitationForRegister(String token, String email) {
        if (!MemberInvitationTokenUtils.isWellFormed(token)) {
            throw MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID);
        }
        MemberInvitationEntity entity = memberInvitationRepository
                .findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token))
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID));
        if (entity.isDeleted() || !entity.isOpen() || entity.isExpired(ZonedDateTime.now())) {
            throw MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID);
        }
        if (!entity.isEmailType() || !StringUtils.hasText(entity.getEmail()) || !StringUtils.hasText(email)
                || !entity.getEmail().equalsIgnoreCase(email.trim())) {
            throw new MemberInvitationException(403, MemberInvitationException.CODE_EMAIL_MISMATCH,
                    I18Consts.I18N_MEMBER_INVITATION_EMAIL_MISMATCH);
        }
        OrganizationEntity org = organizationRepository.findByUid(entity.getOrgUid())
                .filter(o -> !o.isDeleted() && !Boolean.FALSE.equals(o.getEnabled()))
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID));
        return entity;
    }

    /**
     * 匿名预检：无效/过期/撤销统一返回 valid=false + 泛化 reason；有效 EMAIL 邀请只返回脱敏邮箱。
     */
    public MemberInvitationResponse acceptInfo(MemberInvitationRequest request) {
        MemberInvitationResponse invalid = MemberInvitationResponse.builder()
                .valid(false)
                .reason(MemberInvitationException.CODE_INVALID_TOKEN)
                .build();
        String token = request.getToken();
        if (!MemberInvitationTokenUtils.isWellFormed(token)) {
            return invalid;
        }
        Optional<MemberInvitationEntity> optional = memberInvitationRepository
                .findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token));
        if (optional.isEmpty() || optional.get().isDeleted()) {
            return invalid;
        }
        MemberInvitationEntity entity = optional.get();
        if (!entity.isOpen() || entity.isExpired(ZonedDateTime.now())) {
            return invalid;
        }
        OrganizationEntity org = organizationRepository.findByUid(entity.getOrgUid()).orElse(null);
        if (org == null || org.isDeleted() || Boolean.FALSE.equals(org.getEnabled())) {
            return invalid;
        }
        return MemberInvitationResponse.builder()
                .uid(entity.getUid())
                .valid(true)
                .inviteType(entity.getInviteType())
                .orgUid(org.getUid())
                .orgName(org.getName())
                .orgLogo(org.getLogo())
                .email(entity.isEmailType() && StringUtils.hasText(entity.getEmail())
                        ? MemberInvitationTokenUtils.maskEmail(entity.getEmail())
                        : null)
                .expiresAt(entity.getExpiresAt())
                .build();
    }

    /**
     * 已登录用户接受邀请。事务内：悲观锁 → 校验 → 邮箱绑定 → 激活成员 → 写接受记录 → 更新状态/计数。
     */
    @Transactional
    public MemberInvitationResponse accept(MemberInvitationRequest request) {
        UserEntity currentUser = authService.getUser();
        if (currentUser == null || !StringUtils.hasText(currentUser.getUid())) {
            throw MemberInvitationException.forbidden("LOGIN_REQUIRED", I18Consts.I18N_LOGIN_REQUIRED);
        }
        String token = request.getToken();
        if (!MemberInvitationTokenUtils.isWellFormed(token)) {
            throw MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID);
        }
        MemberInvitationEntity entity = memberInvitationRepository
                .findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token))
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID));
        if (entity.isDeleted() || !entity.isOpen() || entity.isExpired(ZonedDateTime.now())) {
            throw MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID);
        }
        OrganizationEntity org = organizationRepository.findByUid(entity.getOrgUid())
                .filter(o -> !o.isDeleted() && !Boolean.FALSE.equals(o.getEnabled()))
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID));

        UserEntity managedUser = userService.findByUidWithOrganizations(currentUser.getUid())
                .orElseThrow(() -> MemberInvitationException.forbidden("LOGIN_REQUIRED", I18Consts.I18N_LOGIN_REQUIRED));

        // EMAIL 邀请：当前账号邮箱必须已验证且与目标邮箱一致（大小写不敏感）
        if (entity.isEmailType()) {
            if (!StringUtils.hasText(entity.getEmail())) {
                throw MemberInvitationException.invalidToken(I18Consts.I18N_MEMBER_INVITATION_INVALID);
            }
            if (!StringUtils.hasText(managedUser.getEmail())
                    || !entity.getEmail().equalsIgnoreCase(managedUser.getEmail().trim())) {
                throw new MemberInvitationException(403, MemberInvitationException.CODE_EMAIL_MISMATCH,
                        I18Consts.I18N_MEMBER_INVITATION_EMAIL_MISMATCH);
            }
            if (!managedUser.isEmailVerified()) {
                throw new MemberInvitationException(403, MemberInvitationException.CODE_EMAIL_NOT_VERIFIED,
                        I18Consts.I18N_MEMBER_INVITATION_EMAIL_NOT_VERIFIED);
            }
        }

        boolean acceptedBefore = memberInvitationAcceptanceRepository
                .existsByInvitationUidAndAcceptedUserUid(entity.getUid(), managedUser.getUid());
        if (acceptedBefore) {
            // 已接受过：幂等返回，不重复计数
            return convertToResponse(entity);
        }

        // 已是有效成员：仅记录接受关系，不重复建成员、不做容量校验
        Optional<MemberEntity> existingMember = memberRepository.findByUserAndOrgUidAndDeletedFalse(managedUser,
                org.getUid());
        MemberEntity member;
        if (existingMember.isPresent()) {
            member = existingMember.get();
            if (!MemberStatusEnum.ACTIVE.name().equalsIgnoreCase(member.getStatus())) {
                member.setStatus(MemberStatusEnum.ACTIVE.name());
                memberRepository.save(member);
            }
        } else {
            try {
                member = memberRestService.activateMemberForUser(managedUser, org);
            } catch (OrgMaxMembersExceededException e) {
                // 容量已满：邀请保持 OPEN，容量释放后可重试
                throw new MemberInvitationException(403, "MEMBER_CAPACITY_FULL", e.getMessage());
            }
        }

        memberInvitationAcceptanceRepository.save(MemberInvitationAcceptanceEntity.builder()
                .uid(uidUtils.getUid())
                .orgUid(org.getUid())
                .userUid(managedUser.getUid())
                .invitationUid(entity.getUid())
                .acceptedUserUid(managedUser.getUid())
                .acceptedMemberUid(member != null ? member.getUid() : null)
                .acceptedAt(ZonedDateTime.now())
                .build());
        entity.setAcceptedCount(entity.getAcceptedCount() + 1);
        if (entity.isEmailType()) {
            entity.setStatus(MemberInvitationStatusEnum.ACCEPTED.name());
        }
        save(entity);
        return convertToResponse(entity);
    }

    // ===================== 过期刷新 =====================

    /** 每日 03:30 将过期 OPEN 邀请置为 EXPIRED；接受接口仍按 expiresAt 强制校验，不依赖本任务 */
    @Scheduled(cron = "0 30 3 * * ?")
    public void expireOpenInvitations() {
        ZonedDateTime now = ZonedDateTime.now();
        int updated = 0;
        for (MemberInvitationEntity entity : memberInvitationRepository
                .findAllExpired(MemberInvitationStatusEnum.OPEN.name(), now)) {
            entity.setStatus(MemberInvitationStatusEnum.EXPIRED.name());
            memberInvitationRepository.save(entity);
            updated++;
        }
        if (updated > 0) {
            log.info("expired {} open member invitations", updated);
        }
    }

    // ===================== 内部 =====================

    private MemberInvitationEntity requireInvitationInCurrentOrg(String uid) {
        String orgUid = requireCurrentOrgUid();
        return findByUid(uid)
                .filter(e -> StringUtils.hasText(e.getOrgUid()) && e.getOrgUid().equals(orgUid))
                .orElseThrow(() -> MemberInvitationException.invalidToken(I18Consts.I18N_RESOURCE_NOT_FOUND));
    }

    private MemberInvitationEntity requireOpenInvitationInCurrentOrg(String uid) {
        MemberInvitationEntity entity = requireInvitationInCurrentOrg(uid);
        if (!entity.isOpen() || entity.isExpired(ZonedDateTime.now())) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_MEMBER_INVITATION_STATE_INVALID);
        }
        return entity;
    }

    private String requireCurrentOrgUid() {
        UserEntity user = authService.getUser();
        if (user == null || !StringUtils.hasText(user.getUid())) {
            throw MemberInvitationException.forbidden("LOGIN_REQUIRED", I18Consts.I18N_LOGIN_REQUIRED);
        }
        if (!StringUtils.hasText(user.getOrgUid())) {
            throw MemberInvitationException.badRequest(MemberInvitationException.CODE_BAD_REQUEST,
                    I18Consts.I18N_ORG_UID_REQUIRED);
        }
        return user.getOrgUid();
    }

    private void enforceOrgAdminOnly(String action) {
        if (authService.isOrgAdminOrSuperUser()) {
            return;
        }
        log.warn("Member invitation {} denied: only org admin can perform this action, currentUser={}",
                action, authService.getUser() != null ? authService.getUser().getUid() : null);
        throw MemberInvitationException.forbidden("FORBIDDEN", I18Consts.I18N_MEMBER_INVITATION_ADMIN_ONLY);
    }

    private MemberInvitationEntity newEntity(String orgUid, MemberInvitationTypeEnum type, String email,
            String nickname, String token, ZonedDateTime expiresAt) {
        UserEntity currentUser = authService.getUser();
        return MemberInvitationEntity.builder()
                .uid(uidUtils.getUid())
                .orgUid(orgUid)
                .userUid(currentUser != null ? currentUser.getUid() : null)
                .inviteType(type.name())
                .email(email)
                .nickname(StringUtils.hasText(nickname) ? nickname.trim() : null)
                .tokenHash(MemberInvitationTokenUtils.sha256Hex(token))
                .status(MemberInvitationStatusEnum.OPEN.name())
                .acceptedCount(0)
                .expiresAt(expiresAt)
                .emailSendAttempts(0)
                .build();
    }

    private ZonedDateTime resolveExpiresAt(MemberInvitationRequest request) {
        int hours = request.getExpiresHours() != null && request.getExpiresHours() > 0
                ? Math.min(request.getExpiresHours(), MAX_EXPIRE_HOURS)
                : DEFAULT_EXPIRE_DAYS * 24;
        return ZonedDateTime.now().plusHours(hours);
    }

    /** 列表展示用：过期 OPEN 记录按 EXPIRED 展示，不落库 */
    private MemberInvitationEntity effectiveState(MemberInvitationEntity entity, ZonedDateTime now) {
        if (!entity.isOpen() || !entity.isExpired(now)) {
            return entity;
        }
        MemberInvitationEntity copy = MemberInvitationEntity.builder()
                .uid(entity.getUid()).orgUid(entity.getOrgUid()).userUid(entity.getUserUid())
                .email(entity.getEmail()).nickname(entity.getNickname())
                .inviteType(entity.getInviteType()).tokenHash(entity.getTokenHash())
                .status(MemberInvitationStatusEnum.EXPIRED.name())
                .acceptedCount(entity.getAcceptedCount()).expiresAt(entity.getExpiresAt())
                .revokedAt(entity.getRevokedAt()).revokedReason(entity.getRevokedReason())
                .emailLastSentAt(entity.getEmailLastSentAt())
                .emailSendAttempts(entity.getEmailSendAttempts())
                .lastEmailErrorCode(entity.getLastEmailErrorCode())
                .build();
        copy.setId(entity.getId());
        copy.setCreatedAt(entity.getCreatedAt());
        copy.setUpdatedAt(entity.getUpdatedAt());
        return copy;
    }

    private EmailSendResult sendInvitationEmail(MemberInvitationEntity entity, String adminBaseUrl,
            EmailProviderEntity provider, String plainToken) {
        entity.setEmailSendAttempts(entity.getEmailSendAttempts() + 1);
        entity.setEmailLastSentAt(ZonedDateTime.now());
        OrganizationEntity org = organizationRepository.findByUid(entity.getOrgUid()).orElse(null);
        UserEntity inviter = StringUtils.hasText(entity.getUserUid())
                ? userService.findByUid(entity.getUserUid()).orElse(null)
                : null;
        String inviteUrl = buildInviteUrl(adminBaseUrl, plainToken);
        EmailTemplateEntity template = findInvitationTemplate();
        String subject = renderSubject(template, org);
        String html = renderContent(template, org, entity, inviter, inviteUrl);
        if (provider != null) {
            return emailPushSendService.sendMemberInvitationEmail(provider, entity.getEmail(), subject, html,
                    entity.getOrgUid());
        }
        com.bytedesk.core.email_provider.EmailSendResult result = emailSendService.sendHtmlEmail(
                entity.getEmail(), EMAIL_PURPOSE, subject, html);
        if (result.isSuccess()) {
            return EmailSendResult.success();
        }
        // 平台 SMTP 回退分支：无异常对象，按错误信息粗粒度归类（配置错误 vs 其它）
        String message = result.getErrorMessage() == null ? "" : result.getErrorMessage();
        String category = message.contains(I18Consts.I18N_EMAIL_SERVICE_CONFIG_ERROR) ? "CONNECT_FAILED"
                : "SEND_FAILED";
        return new EmailSendResult(false, message, category);
    }

    private EmailTemplateEntity findInvitationTemplate() {
        try {
            return emailTemplateRepository.findByUid(EmailTemplateInitData.MEMBER_INVITATION_UID)
                    .filter(t -> Boolean.TRUE.equals(t.getEnabled()))
                    .orElse(null);
        } catch (Exception e) {
            log.warn("读取成员邀请邮件模板失败，回退默认模板: {}", e.getMessage());
            return null;
        }
    }

    private String renderSubject(EmailTemplateEntity template, OrganizationEntity org) {
        String subject = template != null && StringUtils.hasText(template.getSubject()) ? template.getSubject()
                : EmailTemplateInitData.MEMBER_INVITATION_SUBJECT;
        return subject.replace("#{orgName}", htmlEscape(org != null ? org.getName() : ""));
    }

    private String renderContent(EmailTemplateEntity template, OrganizationEntity org, MemberInvitationEntity entity,
            UserEntity inviter, String inviteUrl) {
        String content = template != null && StringUtils.hasText(template.getContent()) ? template.getContent()
                : EmailTemplateInitData.MEMBER_INVITATION_CONTENT;
        String orgName = org != null && StringUtils.hasText(org.getName()) ? org.getName() : "";
        String inviterName = inviter != null && StringUtils.hasText(inviter.getNickname()) ? inviter.getNickname()
                : (inviter != null && StringUtils.hasText(inviter.getUsername()) ? inviter.getUsername() : "");
        String nickname = StringUtils.hasText(entity.getNickname()) ? entity.getNickname()
                : (StringUtils.hasText(entity.getEmail()) ? MemberInvitationTokenUtils.maskEmail(entity.getEmail())
                        : "");
        String expiresAt = entity.getExpiresAt() != null
                ? EMAIL_DATE_FORMATTER.format(entity.getExpiresAt().withZoneSameInstant(ZoneId.systemDefault()))
                : "";
        return content
                .replace("#{orgName}", htmlEscape(orgName))
                .replace("#{nickname}", htmlEscape(nickname))
                .replace("#{inviterNickname}", htmlEscape(inviterName))
                .replace("#{email}", htmlEscape(StringUtils.hasText(entity.getEmail()) ? entity.getEmail() : ""))
                .replace("#{expiresAt}", htmlEscape(expiresAt))
                .replace("#{inviteUrl}", htmlEscape(inviteUrl));
    }

    /** 链接只由已校验的 admin 基址 + 安全 token 字符集构造，使用 fragment 承载 token */
    private String buildInviteUrl(String adminBaseUrl, String plainToken) {
        String base = adminBaseUrl.endsWith("/") ? adminBaseUrl.substring(0, adminBaseUrl.length() - 1)
                : adminBaseUrl;
        return base + "/auth/register#invite=" + plainToken;
    }

    private String resolveAdminBaseUrl() {
        if (bytedeskProperties.getCustom() != null
                && StringUtils.hasText(bytedeskProperties.getCustom().getAdminHtmlUrl())) {
            String url = bytedeskProperties.getCustom().getAdminHtmlUrl().trim();
            return url.matches("^https?://\\S+$") ? url : null;
        }
        return null;
    }

    private EmailProviderEntity resolveEmailProvider(String orgUid) {
        return emailProviderRepository
                .findFirstByOrgUidAndTypeAndEnabledTrueAndDeletedFalse(orgUid, EmailProviderTypeEnum.SERVICE.name())
                .orElse(null);
    }

    private boolean isPlatformEmailConfigured() {
        try {
            return emailSendService.getPlatformEmailConfig(EMAIL_PURPOSE) != null
                    || emailSendService.hasStaticMailSender();
        } catch (Exception e) {
            return false;
        }
    }

    private String mapEmailErrorCode(EmailSendResult result) {
        if (result == null) {
            return MemberInvitationEmailResult.REASON_EMAIL_SEND_FAILED;
        }
        String errorCategory = result.getErrorCategory();
        if (!StringUtils.hasText(errorCategory) || "SEND_FAILED".equals(errorCategory)) {
            return MemberInvitationEmailResult.REASON_EMAIL_SEND_FAILED;
        }
        return errorCategory;
    }

    private static boolean isValidEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return false;
        }
        return email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    }

    private static String htmlEscape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    // ===================== BaseRestService =====================

    @Override
    public MemberInvitationResponse create(MemberInvitationRequest request) {
        throw new UnsupportedOperationException("use createLink/createEmail");
    }

    @Override
    public MemberInvitationResponse update(MemberInvitationRequest request) {
        throw new UnsupportedOperationException("invitations are immutable; use revoke/resend");
    }

    @Override
    public MemberInvitationEntity handleOptimisticLockingFailureException(
            ObjectOptimisticLockingFailureException e, MemberInvitationEntity entity) {
        return memberInvitationRepository.findById(entity.getId()).map(latest -> {
            latest.setStatus(entity.getStatus());
            latest.setTokenHash(entity.getTokenHash());
            latest.setAcceptedCount(entity.getAcceptedCount());
            latest.setRevokedAt(entity.getRevokedAt());
            latest.setRevokedReason(entity.getRevokedReason());
            latest.setEmailLastSentAt(entity.getEmailLastSentAt());
            latest.setEmailSendAttempts(entity.getEmailSendAttempts());
            latest.setLastEmailErrorCode(entity.getLastEmailErrorCode());
            latest.setDeleted(entity.isDeleted());
            return memberInvitationRepository.save(latest);
        }).orElse(null);
    }

    @Override
    protected MemberInvitationEntity doSave(MemberInvitationEntity entity) {
        return memberInvitationRepository.save(entity);
    }

    @Override
    public MemberInvitationResponse convertToResponse(MemberInvitationEntity entity) {
        MemberInvitationResponse response = MemberInvitationResponse.builder()
                .uid(entity.getUid())
                .userUid(entity.getUserUid())
                .orgUid(entity.getOrgUid())
                .email(entity.getEmail())
                .nickname(entity.getNickname())
                .inviteType(entity.getInviteType())
                .status(entity.getStatus())
                .acceptedCount(entity.getAcceptedCount())
                .expiresAt(entity.getExpiresAt())
                .revokedAt(entity.getRevokedAt())
                .revokedReason(entity.getRevokedReason())
                .emailLastSentAt(entity.getEmailLastSentAt())
                .emailSendAttempts(entity.getEmailSendAttempts())
                .lastEmailErrorCode(entity.getLastEmailErrorCode())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
        // 列表永不返回 token/hash；token 由创建/轮换方法显式 set
        if (StringUtils.hasText(entity.getUserUid())) {
            userService.findByUid(entity.getUserUid()).ifPresent(inviter -> response
                    .setInviter(UserResponseContact.builder()
                            .uid(inviter.getUid())
                            .username(inviter.getUsername())
                            .nickname(inviter.getNickname())
                            .avatar(inviter.getAvatar())
                            .email(inviter.getEmail())
                            .mobile(inviter.getMobile())
                            .build()));
        }
        return response;
    }

    @Override
    protected Specification<MemberInvitationEntity> createSpecification(MemberInvitationRequest request) {
        return MemberInvitationSpecification.search(request, authService);
    }

    @Override
    protected Page<MemberInvitationEntity> executePageQuery(Specification<MemberInvitationEntity> spec,
            Pageable pageable) {
        return memberInvitationRepository.findAll(spec, pageable);
    }

}
