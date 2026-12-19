package com.bytedesk.core.member.invitation;

import com.bytedesk.core.base.BasePermissions;

public class MemberInvitationPermissions extends BasePermissions {

	// 模块前缀
	public static final String MEMBER_INVITATION_PREFIX = "MEMBER_INVITATION_";

	// 模块名称，用于权限检查
	public static final String MODULE_NAME = "MEMBER_INVITATION";

	// 统一权限（不在权限字符串中编码层级）
	public static final String MEMBER_INVITATION_READ = "MEMBER_INVITATION_READ";
	public static final String MEMBER_INVITATION_CREATE = "MEMBER_INVITATION_CREATE";
	public static final String MEMBER_INVITATION_UPDATE = "MEMBER_INVITATION_UPDATE";
	public static final String MEMBER_INVITATION_DELETE = "MEMBER_INVITATION_DELETE";

	// PreAuthorize 表达式
	public static final String HAS_MEMBER_INVITATION_READ = "hasAuthority('" + MEMBER_INVITATION_READ + "')";
	public static final String HAS_MEMBER_INVITATION_CREATE = "hasAuthority('" + MEMBER_INVITATION_CREATE + "')";
	public static final String HAS_MEMBER_INVITATION_UPDATE = "hasAuthority('" + MEMBER_INVITATION_UPDATE + "')";
	public static final String HAS_MEMBER_INVITATION_DELETE = "hasAuthority('" + MEMBER_INVITATION_DELETE + "')";

}
