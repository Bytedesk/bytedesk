/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 11:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Volcengine Ark tool-calling package: Responses API {@code tools[]} with built-in tools, function calling and MCP.
 *
 * 火山引擎方舟 工具调用 子包，在 Responses API 的 {@code tools[]} 上封装六类工具：自定义函数（Function Calling）、
 * 联网搜索、图像处理、私域知识库搜索、云部署 MCP / Remote MCP（含审批两轮）、豆包助手，支持任意混合。
 * 按内置工具自动追加 Beta 阶段所需的 {@code ark-beta-*} 请求头。
 *
 * <p>工具概述：https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.tool;

import org.jspecify.annotations.NullMarked;
