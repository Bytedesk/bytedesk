/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-10-02 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.upload.minio;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * S3 兼容对象存储启用条件：
 * 仅 bytedesk.storage.provider=s3 时装配（启动期静态判定，用于配置类 Bean）。
 *
 * 注意：运行期 SuperDisk 后台可将 provider 热切换为 s3（DB 覆盖值），
 * 该场景由 UploadMinioService 运行时判定 + 懒重建客户端支持，
 * 不再依赖此启动期条件；此条件仅保留给仍需要启动期判定的场景（如 UploadMinioRestController）。
 */
public class S3StorageEnabledCondition implements Condition {

    public static final String PROPERTY_STORAGE_PROVIDER = "bytedesk.storage.provider";
    public static final String PROVIDER_S3 = "s3";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String provider = context.getEnvironment().getProperty(PROPERTY_STORAGE_PROVIDER);
        return PROVIDER_S3.equalsIgnoreCase(provider);
    }
}
