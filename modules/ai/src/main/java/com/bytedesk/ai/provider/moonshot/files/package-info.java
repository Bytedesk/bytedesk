/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Moonshot files package: the OpenAI Files-compatible API of the Kimi open platform.
 *
 * Kimi 文件接口子包，提供 OpenAI {@code /v1/files} 兼容的文件管理：上传（purpose=file-extract /
 * image / video / batch）、列出文件、获取文件信息、获取 file-extract 文件的 Markdown 提取内容、删除文件。
 *
 * <p>
 * 基址为 {@code https://api.moonshot.cn/v1}，通过 {@code spring.ai.moonshot.base-url} 配置并经
 * {@code MoonshotUrlUtils#normalizeBaseUrl} 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * 单文件上限 100 MiB，组织总存储量默认 10 GiB。
 * </p>
 *
 * https://platform.kimi.com/docs/api/files-upload
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.moonshot.files;

import org.jspecify.annotations.NullMarked;
