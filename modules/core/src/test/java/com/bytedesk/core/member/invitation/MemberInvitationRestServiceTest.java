package com.bytedesk.core.member.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.email_provider.EmailProviderRepository;
import com.bytedesk.core.email_provider.EmailSendService;
import com.bytedesk.core.email_push.EmailPushSendService;
import com.bytedesk.core.email_provider.EmailSendResult;
import com.bytedesk.core.email_template.EmailTemplateRepository;
import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.member.MemberEntity;
import com.bytedesk.core.member.MemberRepository;
import com.bytedesk.core.member.MemberRestService;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.organization.OrganizationEntity;
import com.bytedesk.core.rbac.organization.OrganizationRepository;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.rbac.user.UserService;
import com.bytedesk.core.uid.UidUtils;

@ExtendWith(MockitoExtension.class)
class MemberInvitationRestServiceTest {

    private static final String ORG_UID = "org-1";

    @Mock private MemberInvitationRepository memberInvitationRepository;
    @Mock private MemberInvitationAcceptanceRepository acceptanceRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private MemberRestService memberRestService;
    @Mock private UserService userService;
    @Mock private EmailProviderRepository emailProviderRepository;
    @Mock private EmailTemplateRepository emailTemplateRepository;
    @Mock private EmailPushSendService emailPushSendService;
    @Mock private EmailSendService emailSendService;
    @Mock private BytedeskProperties bytedeskProperties;
    @Mock private UidUtils uidUtils;
    @Mock private AuthService authService;

    private MemberInvitationRestService service;

    @BeforeEach
    void setUp() {
        service = new MemberInvitationRestService(memberInvitationRepository, acceptanceRepository,
                organizationRepository, memberRepository, memberRestService, userService, emailProviderRepository,
                emailTemplateRepository, emailPushSendService, emailSendService, bytedeskProperties, uidUtils);
        // 父类 authService 为 setter 注入，纯单测需手动设置
        ReflectionTestUtils.setField(service, "authService", authService);
    }

    private static UserEntity user(String uid) {
        return UserEntity.builder().uid(uid).username("u-" + uid).nickname("User " + uid)
                .currentOrganization(org(ORG_UID)).build();
    }

    private static OrganizationEntity org(String uid) {
        OrganizationEntity org = new OrganizationEntity();
        org.setUid(uid);
        org.setName("Org " + uid);
        org.setEnabled(true);
        return org;
    }

    private static MemberInvitationEntity openInvitation(String uid, MemberInvitationTypeEnum type, String email,
            String token) {
        return MemberInvitationEntity.builder()
                .uid(uid).orgUid(ORG_UID).userUid("inviter")
                .inviteType(type.name()).email(email)
                .tokenHash(MemberInvitationTokenUtils.sha256Hex(token))
                .status(MemberInvitationStatusEnum.OPEN.name())
                .expiresAt(ZonedDateTime.now().plusDays(1))
                .build();
    }

    private void loginAs(UserEntity user, boolean admin) {
        when(authService.getUser()).thenReturn(user);
        Authentication authentication = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                user, null, admin ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN")) : List.<GrantedAuthority>of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        lenient().when(authService.isOrgAdminOrSuperUser()).thenAnswer(inv -> admin);
    }

    @Test
    void createLinkStoresOnlyTokenHashAndReturnsPlainTokenOnce() {
        loginAs(user("admin-1"), true);
        when(uidUtils.getUid()).thenReturn("inv-1");
        ArgumentCaptor<MemberInvitationEntity> captor = ArgumentCaptor.forClass(MemberInvitationEntity.class);
        when(memberInvitationRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        MemberInvitationResponse response = service.createLink(new MemberInvitationRequest());

        assertThat(response.getToken()).isNotBlank();
        assertThat(response.getToken()).matches("^[A-Za-z0-9_-]{43}$");
        MemberInvitationEntity saved = captor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(MemberInvitationTokenUtils.sha256Hex(response.getToken()));
        assertThat(saved.getTokenHash()).isNotEqualTo(response.getToken());
        assertThat(saved.getInviteType()).isEqualTo(MemberInvitationTypeEnum.LINK.name());
        verify(memberRestService).assertMemberCapacityAvailable(ORG_UID);
    }

    @Test
    void createLinkIsRejectedForNonAdminEvenWithAuthority() {
        UserEntity member = user("member-1");
        loginAs(member, false);

        ApiException ex = assertThrows(ApiException.class, () -> service.createLink(new MemberInvitationRequest()));
        assertThat(ex.code()).isEqualTo("FORBIDDEN");
        verify(memberInvitationRepository, never()).save(any());
    }

    @Test
    void rotateLinkInvalidatesOldToken() {
        loginAs(user("admin-1"), true);
        String oldToken = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity entity = openInvitation("inv-1", MemberInvitationTypeEnum.LINK, null, oldToken);
        when(memberInvitationRepository.findByUid("inv-1")).thenReturn(Optional.of(entity));
        when(memberInvitationRepository.save(any(MemberInvitationEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        MemberInvitationResponse response = service.rotateLink(MemberInvitationRequest.builder().uid("inv-1").build());

        assertThat(response.getToken()).isNotBlank().isNotEqualTo(oldToken);
        assertThat(entity.getTokenHash()).isNotEqualTo(MemberInvitationTokenUtils.sha256Hex(oldToken));
        assertThat(entity.getTokenHash()).isEqualTo(MemberInvitationTokenUtils.sha256Hex(response.getToken()));
    }

    @Test
    void acceptInfoReturnsGenericInvalidForExpiredOrRevokedAndMasksEmail() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity expired = openInvitation("inv-1", MemberInvitationTypeEnum.EMAIL, "someone@example.com", token);
        expired.setExpiresAt(ZonedDateTime.now().minusMinutes(1));
        when(memberInvitationRepository.findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(expired));

        MemberInvitationResponse invalid = service.acceptInfo(MemberInvitationRequest.builder().token(token).build());
        assertThat(invalid.getValid()).isFalse();
        assertThat(invalid.getReason()).isEqualTo(MemberInvitationException.CODE_INVALID_TOKEN);
        assertThat(invalid.getOrgName()).isNull();

        MemberInvitationEntity revoked = openInvitation("inv-2", MemberInvitationTypeEnum.LINK, null, token);
        revoked.setStatus(MemberInvitationStatusEnum.REVOKED.name());
        when(memberInvitationRepository.findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(revoked));
        assertThat(service.acceptInfo(MemberInvitationRequest.builder().token(token).build()).getValid()).isFalse();

        String okToken = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity open = openInvitation("inv-3", MemberInvitationTypeEnum.EMAIL, "someone@example.com", okToken);
        when(memberInvitationRepository.findByTokenHash(MemberInvitationTokenUtils.sha256Hex(okToken)))
                .thenReturn(Optional.of(open));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));
        MemberInvitationResponse valid = service.acceptInfo(MemberInvitationRequest.builder().token(okToken).build());
        assertThat(valid.getValid()).isTrue();
        assertThat(valid.getEmail()).isEqualTo("s***@example.com");
        assertThat(valid.getOrgName()).isEqualTo("Org " + ORG_UID);
    }

    @Test
    void acceptRejectsEmailMismatchAndUnverifiedEmail() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity emailInv = openInvitation("inv-1", MemberInvitationTypeEnum.EMAIL, "target@example.com", token);
        when(memberInvitationRepository.findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(emailInv));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));

        UserEntity other = user("u-1");
        other.setEmail("other@example.com");
        other.setEmailVerified(true);
        when(authService.getUser()).thenReturn(other);
        when(userService.findByUidWithOrganizations("u-1")).thenReturn(Optional.of(other));
        ApiException mismatch = assertThrows(ApiException.class,
                () -> service.accept(MemberInvitationRequest.builder().token(token).build()));
        assertThat(mismatch.code()).isEqualTo(MemberInvitationException.CODE_EMAIL_MISMATCH);

        UserEntity unverified = user("u-2");
        unverified.setEmail("Target@Example.com");
        unverified.setEmailVerified(false);
        when(userService.findByUidWithOrganizations("u-2")).thenReturn(Optional.of(unverified));
        when(authService.getUser()).thenReturn(unverified);
        ApiException notVerified = assertThrows(ApiException.class,
                () -> service.accept(MemberInvitationRequest.builder().token(token).build()));
        assertThat(notVerified.code()).isEqualTo(MemberInvitationException.CODE_EMAIL_NOT_VERIFIED);
        verify(acceptanceRepository, never()).save(any());
        assertThat(emailInv.getStatus()).isEqualTo(MemberInvitationStatusEnum.OPEN.name());
    }

    @Test
    void acceptIsIdempotentForSameUserAndKeepsLinkOpen() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity linkInv = openInvitation("inv-1", MemberInvitationTypeEnum.LINK, null, token);
        when(memberInvitationRepository.findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(linkInv));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));

        UserEntity u1 = user("u-1");
        when(userService.findByUidWithOrganizations("u-1")).thenReturn(Optional.of(u1));
        when(authService.getUser()).thenReturn(u1);
        // 第二次：已有接受记录 → 幂等返回，不重复计数
        when(acceptanceRepository.existsByInvitationUidAndAcceptedUserUid("inv-1", "u-1")).thenReturn(false, true);
        when(memberRepository.findByUserAndOrgUidAndDeletedFalse(any(), eq(ORG_UID))).thenReturn(Optional.empty());
        MemberEntity member = MemberEntity.builder().uid("m-1").orgUid(ORG_UID).build();
        when(memberRestService.activateMemberForUser(any(), any())).thenReturn(member);
        when(uidUtils.getUid()).thenReturn("acc-1");
        when(memberInvitationRepository.save(any(MemberInvitationEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        service.accept(MemberInvitationRequest.builder().token(token).build());
        assertThat(linkInv.getAcceptedCount()).isEqualTo(1);
        assertThat(linkInv.getStatus()).isEqualTo(MemberInvitationStatusEnum.OPEN.name());
        verify(acceptanceRepository).save(any(MemberInvitationAcceptanceEntity.class));

        service.accept(MemberInvitationRequest.builder().token(token).build());
        assertThat(linkInv.getAcceptedCount()).isEqualTo(1);
        verify(acceptanceRepository).save(any(MemberInvitationAcceptanceEntity.class));
        verify(memberRestService).activateMemberForUser(any(), any());
    }

    @Test
    void acceptEmailInvitationMarksAcceptedOnce() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity emailInv = openInvitation("inv-1", MemberInvitationTypeEnum.EMAIL, "target@example.com", token);
        when(memberInvitationRepository.findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(emailInv));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));
        UserEntity u = user("u-1");
        u.setEmail("Target@Example.com".toLowerCase());
        u.setEmailVerified(true);
        when(userService.findByUidWithOrganizations("u-1")).thenReturn(Optional.of(u));
        when(authService.getUser()).thenReturn(u);
        when(acceptanceRepository.existsByInvitationUidAndAcceptedUserUid(anyString(), anyString())).thenReturn(false);
        // 已是有效成员：不重复建成员，不做容量校验
        when(memberRepository.findByUserAndOrgUidAndDeletedFalse(any(), eq(ORG_UID)))
                .thenReturn(Optional.of(MemberEntity.builder().uid("m-1").orgUid(ORG_UID).status("INVITING").build()));
        when(memberRepository.save(any(MemberEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(uidUtils.getUid()).thenReturn("acc-1");
        when(memberInvitationRepository.save(any(MemberInvitationEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        MemberInvitationResponse response = service.accept(MemberInvitationRequest.builder().token(token).build());

        assertThat(emailInv.getStatus()).isEqualTo(MemberInvitationStatusEnum.ACCEPTED.name());
        assertThat(emailInv.getAcceptedCount()).isEqualTo(1);
        assertThat(response.getUid()).isEqualTo("inv-1");
        verify(memberRestService, never()).activateMemberForUser(any(), any());
    }

    @Test
    void acceptRejectsExpiredTokenEvenWithoutScheduledJob() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity expired = openInvitation("inv-1", MemberInvitationTypeEnum.LINK, null, token);
        expired.setExpiresAt(ZonedDateTime.now().minusSeconds(1));
        when(memberInvitationRepository.findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(expired));
        when(authService.getUser()).thenReturn(user("u-1"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.accept(MemberInvitationRequest.builder().token(token).build()));
        assertThat(ex.code()).isEqualTo(MemberInvitationException.CODE_INVALID_TOKEN);
        verify(acceptanceRepository, never()).save(any());
    }

    @Test
    void acceptRejectsWhenOrgCapacityIsFullAndKeepsInvitationOpen() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity linkInv = openInvitation("inv-1", MemberInvitationTypeEnum.LINK, null, token);
        when(memberInvitationRepository.findByTokenHashForUpdate(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(linkInv));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));
        UserEntity u = user("u-1");
        when(userService.findByUidWithOrganizations("u-1")).thenReturn(Optional.of(u));
        when(authService.getUser()).thenReturn(u);
        when(acceptanceRepository.existsByInvitationUidAndAcceptedUserUid(anyString(), anyString())).thenReturn(false);
        when(memberRepository.findByUserAndOrgUidAndDeletedFalse(any(), eq(ORG_UID))).thenReturn(Optional.empty());
        when(memberRestService.activateMemberForUser(any(), any())).thenThrow(
                new com.bytedesk.core.exception.OrgMaxMembersExceededException(ORG_UID, "Org", 20, 20L, "full"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.accept(MemberInvitationRequest.builder().token(token).build()));
        assertThat(ex.code()).isEqualTo("MEMBER_CAPACITY_FULL");
        assertThat(linkInv.getStatus()).isEqualTo(MemberInvitationStatusEnum.OPEN.name());
        assertThat(linkInv.getAcceptedCount()).isZero();
    }

    @Test
    void createEmailFailsWholeBatchWhenAdminUrlMissingWithoutCreatingRecords() {
        loginAs(user("admin-1"), true);
        when(bytedeskProperties.getCustom()).thenReturn(new BytedeskProperties.Custom());

        List<MemberInvitationEmailResult> results = service.createEmail(
                MemberInvitationRequest.builder().emails(List.of("a@example.com", "B@Example.com")).build());

        assertThat(results).hasSize(2);
        assertThat(results).allSatisfy(r -> {
            assertThat(r.getStatus()).isEqualTo(MemberInvitationEmailResult.STATUS_FAILED);
            assertThat(r.getReasonCode()).isEqualTo(MemberInvitationEmailResult.REASON_ADMIN_URL_NOT_CONFIGURED);
        });
        verify(memberInvitationRepository, never()).save(any());
    }

    @Test
    void createEmailRotatesPerRecipientAndRecordsSanitizedErrorCodeOnFailure() {
        loginAs(user("admin-1"), true);
        BytedeskProperties.Custom custom = new BytedeskProperties.Custom();
        custom.setAdminHtmlUrl("https://example.com/admin");
        when(bytedeskProperties.getCustom()).thenReturn(custom);
        when(emailProviderRepository.findFirstByOrgUidAndTypeAndEnabledTrueAndDeletedFalse(anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(emailSendService.getPlatformEmailConfig(anyString())).thenReturn(null);
        when(emailSendService.hasStaticMailSender()).thenReturn(true);
        when(uidUtils.getUid()).thenReturn("inv-a", "inv-b");
        when(memberInvitationRepository.countByOrgUidAndEmailIgnoreCaseAndInviteTypeAndStatusAndDeletedFalse(
                anyString(), anyString(), anyString(), anyString())).thenReturn(0);
        ArgumentCaptor<MemberInvitationEntity> captor = ArgumentCaptor.forClass(MemberInvitationEntity.class);
        when(memberInvitationRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));
        when(emailSendService.sendHtmlEmail(eq("a@example.com"), anyString(), anyString(), anyString()))
                .thenReturn(EmailSendResult.success());
        when(emailSendService.sendHtmlEmail(eq("b@example.com"), anyString(), anyString(), anyString()))
                .thenReturn(EmailSendResult.failure(EmailSendResult.SendCodeErrorType.SEND_FAILED,
                        "smtp auth rejected"));

        List<MemberInvitationEmailResult> results = service.createEmail(
                MemberInvitationRequest.builder().emails(List.of("a@example.com", "b@example.com")).build());

        assertThat(results).hasSize(2);
        MemberInvitationEmailResult a = results.get(0);
        MemberInvitationEmailResult b = results.get(1);
        assertThat(a.getStatus()).isEqualTo(MemberInvitationEmailResult.STATUS_SENT);
        assertThat(b.getStatus()).isEqualTo(MemberInvitationEmailResult.STATUS_CREATED);
        assertThat(b.getReasonCode()).isEqualTo(MemberInvitationEmailResult.REASON_EMAIL_SEND_FAILED);
        assertThat(captor.getAllValues()).allSatisfy(e -> assertThat(e.getTokenHash()).hasSize(64));
        // 邮件链接使用 fragment 承载 token，且不进 query string
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(emailSendService).sendHtmlEmail(eq("a@example.com"), anyString(), anyString(), html.capture());
        assertThat(html.getValue()).contains("https://example.com/admin/auth/register#invite=");
    }

    @Test
    void validateInvitationForRegisterRequiresEmailTypeAndMatchingEmail() {
        String token = MemberInvitationTokenUtils.generate();
        MemberInvitationEntity emailInv = openInvitation("inv-1", MemberInvitationTypeEnum.EMAIL, "target@example.com", token);
        when(memberInvitationRepository.findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(emailInv));
        when(organizationRepository.findByUid(ORG_UID)).thenReturn(Optional.of(org(ORG_UID)));

        assertThat(service.validateInvitationForRegister(token, "Target@Example.com")).isSameAs(emailInv);
        ApiException mismatch = assertThrows(ApiException.class,
                () -> service.validateInvitationForRegister(token, "other@example.com"));
        assertThat(mismatch.code()).isEqualTo(MemberInvitationException.CODE_EMAIL_MISMATCH);

        MemberInvitationEntity linkInv = openInvitation("inv-2", MemberInvitationTypeEnum.LINK, null, token);
        when(memberInvitationRepository.findByTokenHash(MemberInvitationTokenUtils.sha256Hex(token)))
                .thenReturn(Optional.of(linkInv));
        ApiException notEmail = assertThrows(ApiException.class,
                () -> service.validateInvitationForRegister(token, "target@example.com"));
        assertThat(notEmail.code()).isEqualTo(MemberInvitationException.CODE_EMAIL_MISMATCH);
    }

}
