/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 09:39:27
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.managedagent;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 智谱 Managed Agents 配置
 * https://docs.bigmodel.cn/cn/managed-agents/quickstart
 *
 * <p>
 * Managed Agents 是独立的 HTTP + SSE 接口，与 Chat/Embedding 使用的开放平台域名不同，
 * 所有请求需携带版本头 zai-version 与 Beta 头 zai-beta。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.zhipuai.managed-agent")
public class ZhipuaiManagedAgentProperties {

    /** 是否启用 Managed Agents 接口 */
    private boolean enabled = false;

    /** Managed Agents 基础地址 */
    private String baseUrl = "https://agent-api.bigmodel.cn/api/agent/managed";

    /** API Key，为空时回退到 spring.ai.zhipuai.api-key */
    private String apiKey = "";

    /** 版本头 zai-version */
    private String apiVersion = "2026-05-26";

    /** Beta 头 zai-beta */
    private String beta = "managed-agents-2026-09-22";

    /** 创建 Agent 时默认模型 */
    private String defaultModel = "glm-5.3";

    /** 创建 Agent 时默认工具集；省略 tools 不会自动启用内置工具 */
    private String defaultToolset = "agent_toolset_20260601";

    /** 创建 Environment 时默认名称 */
    private String defaultEnvironmentName = "bytedesk-managed-agent-env";

    /** SSE 流空闲读取超时（秒），0 表示不超时 */
    private long sseReadTimeoutSeconds = 600;
}
