/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek Files 子包：上传 / 列出 / 查询 / 删除文件，返回可在对话补全请求中引用的 {@code file_id}。
 *
 * <p>
 * 通过 {@code RestClient} 直调官方 Files API（不经过 Spring AI，{@code spring-ai-deepseek} 仅覆盖 chat）：
 * </p>
 * <pre>
 * POST   {base-url}/files              multipart/form-data（purpose 必须排在 file 之前）
 * GET    {base-url}/files?after=&limit=&order=&purpose=
 * GET    {base-url}/files/{file_id}
 * DELETE {base-url}/files/{file_id}
 * Authorization: Bearer {api-key}
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.deepseek.base-url} / {@code spring.ai.deepseek.api-key}，
 * 也可按请求传 {@code providerUid} 使用后台配置的 provider；不受 {@code spring.ai.deepseek.chat.enabled} 约束。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/files_api
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.file;

import org.jspecify.annotations.NullMarked;
