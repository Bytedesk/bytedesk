package com.bytedesk.core.member.invitation;

import java.util.ArrayList;
import java.util.List;

import com.bytedesk.core.base.BaseRequest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = false)
@AllArgsConstructor
@NoArgsConstructor
public class MemberInvitationRequest extends BaseRequest {

    private static final long serialVersionUID = 1L;

    /** 创建链接/邮件邀请：有效期（小时），为空时使用默认 7 天 */
    private Integer expiresHours;

    /** 邮件邀请：收件邮箱列表 */
    @Builder.Default
    private List<String> emails = new ArrayList<>();

    /** 邮件邀请：可选昵称，邮件称呼用 */
    private String nickname;

    /** 预检 / 接受：邀请 token（明文，仅请求体传输，不落日志） */
    private String token;

    /** 撤销原因 */
    private String revokedReason;

    /** 列表过滤：LINK / EMAIL */
    private String inviteType;

    /** 列表过滤：OPEN / ACCEPTED / REVOKED / EXPIRED */
    private String status;

}
