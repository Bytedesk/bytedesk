/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek 模型列表子包：列出当前可用模型及其元数据。
 *
 * <p>
 * 通过 {@code RestClient} 直调 {@code GET /models}（不经过 Spring AI）。除 {@code id} / {@code object} /
 * {@code owned_by} 外，元数据字段（展示名称、上下文窗口、输出上限、输入 / 输出模态、推理强度档位、
 * 按协议声明的能力）在模型不可用时可能缺省；{@code api_capabilities} 下的字段因协议而异，以 Map 透传。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/api/list-models/
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.model;

import org.jspecify.annotations.NullMarked;
