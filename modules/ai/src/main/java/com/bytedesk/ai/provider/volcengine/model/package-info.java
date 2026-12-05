/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Volcengine Ark model catalog & control-plane OpenAPI package.
 *
 * 火山引擎方舟 模型目录 + 管控面 OpenAPI 子包：
 * <ul>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkModelService} - 公开模型目录查询（{@code models.json}，本地缓存）
 *       与管控面 OpenAPI 透传（推理接入点 / API Key / 批量推理任务等）</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkOpenApiClient} - 管控面 OpenAPI V4（HMAC-SHA256）签名客户端，纯 JDK 加密</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog} - 目录 DTO 与 OpenAPI 通用响应包裹</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkModelController} - 模型查询 REST 控制器</li>
 * </ul>
 *
 * https://console.volcengine.com/ark/region:cn-beijing/docs/model-list
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.model;

import org.jspecify.annotations.NullMarked;
