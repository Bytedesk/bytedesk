/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-01-23 07:53:01
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-08-26 15:42:04
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.rbac.auth;

import com.bytedesk.core.base.BaseRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * @author 20580156@qq.com
 * @project bytedesk-im
 */
@Data
@EqualsAndHashCode(callSuper=false)
@ToString(onlyExplicitlyIncluded = true)
public class AuthRequest extends BaseRequest {
    
    private static final long serialVersionUID = 1L;

    @ToString.Include
    private String username;
    private String password;
    private String passwordHash; // 密码hash
    private String passwordSalt; // 密码盐
    //
    @ToString.Include
    private Boolean twoFactorEnabled = false; // 是否启用两步验证
    @ToString.Include
    private String country;
    @ToString.Include
    private String mobile;
    @ToString.Include
    private String email;
    private String code;

    // 
    // @NotBlank
    // private String platform = PlatformEnum.BYTEDESK.name();

    // 登录验证码
    private String captchaUid;
    private String captchaCode;

    private String deviceUid;
    
    // 直接在url中传递accessToken，免登录
    private String accessToken;
    // 客户端类型 WEB, ANDROID, IOS 等
    // private String channel;
    
    // 设备信息
    private String device;
    // 修改邮箱、手机号需要记录用户uid和组织uid
    // private String userUid;

    // 
    public String getReceiver() {
        if (this.isEmail()) {
            return this.getEmail();
        }
        if (this.isMobile()) {
            return this.getMobile();
        }
        return null;
    }

    // 
    public Boolean isEmail() {
        return this.getType().toLowerCase().contains("email");
    }

    public Boolean isMobile() {
        return this.getType().toLowerCase().contains("mobile");
    }

}
