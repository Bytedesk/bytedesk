/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-09-04 09:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-09-04 09:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *  Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.system_config.enums;

/**
 * 配置分组（对应后台页面的 Tab 分组）
 */
public enum SystemConfigGroupEnum {
    /** 品牌外观：名称/logo/favicon/描述 */
    BRAND,
    /** 协议与合规：隐私协议/用户协议 */
    AGREEMENT,
    /** 平台客服：访客端纠纷介入通道 */
    PLATFORM_SERVICE,
    /** 大模型问答：全平台问答入口控制 */
    AI,
    /** 实时语音：Qwen-Audio Realtime 中继的平台级兜底（组织级可覆盖） */
    AI_TTS_REALTIME,
    /** 推送：移动端推送凭据（阿里云 EMAS 应用级 appKey/appSecret）下发控制 */
    PUSH,
    /** 微信公众号：模板消息发送使用的公众号/模板 ID/跳转小程序等常量 */
    WECHAT_MP,
    /** 文件上传：本地上传目录/访问地址（SuperDisk 上传配置 Tab） */
    UPLOAD,
    /** 上传安全：大小限制/校验开关（SuperDisk 上传安全 Tab） */
    UPLOAD_SECURITY,
    /** 对象存储：S3 兼容后端（MinIO/RustFS/OSS/COS 等）连接与凭据（SuperDisk 对象存储 Tab） */
    STORAGE
}
