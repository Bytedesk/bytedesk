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

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.base.BaseRestController;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/member/invitation")
@RequiredArgsConstructor
public class MemberInvitationRestController
        extends BaseRestController<MemberInvitationRequest, MemberInvitationRestService> {

    private final MemberInvitationRestService memberInvitationRestService;

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_READ)
    @Operation(summary = "Query Invitations", description = "Paged invitations of current organization")
    @Override
    @GetMapping("/query/org")
    public ResponseEntity<?> queryByOrg(MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.queryByOrg(request)));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_CREATE)
    @Operation(summary = "Create Link Invitation", description = "Create a reusable invitation link; token is returned only once")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_CREATE, description = "create member invitation link")
    @PostMapping("/create/link")
    public ResponseEntity<?> createLink(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.createLink(request)));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_CREATE)
    @Operation(summary = "Create Email Invitations", description = "Batch create and send email invitations")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_CREATE, description = "create member email invitations")
    @PostMapping("/create/email")
    public ResponseEntity<?> createEmail(@RequestBody MemberInvitationRequest request) {
        List<MemberInvitationEmailResult> results = memberInvitationRestService.createEmail(request);
        return ResponseEntity.ok(JsonResult.success(results));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_UPDATE)
    @Operation(summary = "Rotate Link Token", description = "Rotate token of an open invitation; old link becomes invalid immediately")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_UPDATE, description = "rotate member invitation token")
    @PostMapping("/rotate-link")
    public ResponseEntity<?> rotateLink(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.rotateLink(request)));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_UPDATE)
    @Operation(summary = "Resend Email", description = "Rotate token and resend the invitation email")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_UPDATE, description = "resend member invitation email")
    @PostMapping("/resend")
    public ResponseEntity<?> resend(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.resend(request)));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_UPDATE)
    @Operation(summary = "Revoke", description = "Revoke an open invitation")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_UPDATE, description = "revoke member invitation")
    @PostMapping("/revoke")
    public ResponseEntity<?> revoke(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.revoke(request)));
    }

    @PreAuthorize(MemberInvitationPermissions.HAS_MEMBER_INVITATION_DELETE)
    @Operation(summary = "Delete", description = "Soft delete an invitation record")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_DELETE, description = "delete member invitation")
    @Override
    @PostMapping("/delete")
    public ResponseEntity<?> delete(@RequestBody MemberInvitationRequest request) {
        memberInvitationRestService.delete(request);
        return ResponseEntity.ok(JsonResult.success());
    }

    @Operation(summary = "Invitation Preview", description = "Anonymous pre-check by token (JSON body); returns generic result for invalid/expired/revoked")
    @PostMapping("/accept/info")
    public ResponseEntity<?> acceptInfo(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.acceptInfo(request)));
    }

    @Operation(summary = "Accept Invitation", description = "Accept invitation for current authenticated user")
    @ActionAnnotation(title = I18Consts.I18N_MEMBER_INVITATION, action = I18Consts.I18N_ACTION_UPDATE, description = "accept member invitation")
    @PostMapping("/accept")
    public ResponseEntity<?> accept(@RequestBody MemberInvitationRequest request) {
        return ResponseEntity.ok(JsonResult.success(memberInvitationRestService.accept(request)));
    }

}
