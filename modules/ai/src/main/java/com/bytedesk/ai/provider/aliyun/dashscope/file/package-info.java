/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 09:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DashScope 原生文件接口：
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileService} —— {@code /api/v1/files}：上传（{@code X-DashScope-OssResourceResolve}）、列表、详情、删除；按 ID 操作仅管理员；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeTempFileService} —— 临时上传凭证 → 服务端中转到 OSS → {@code oss://} URL；<b>默认关闭</b>
 *     （{@code spring.ai.aliyun.rest.temp-file.enabled=false}），官方明确不用于生产 / 高并发。</li>
 * </ul>
 *
 * <p>入口 {@code /api/v1/aliyun/dashscope/files[/{fileId}]}、{@code /files/temp}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.file;

import org.jspecify.annotations.NullMarked;
