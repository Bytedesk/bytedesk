/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:15:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * DeepSeek 直连接口（Files / Tools / Responses 等）共用的连接配置。
 *
 * <p>
 * 复用 {@code spring.ai.deepseek.base-url} 与 {@code spring.ai.deepseek.api-key}，
 * 与 {@code SpringAIDeepseekChatConfig} 使用同一组属性，因此不需要额外配置即可工作。
 * 与 chat 不同，本配置<b>不</b>受 {@code spring.ai.deepseek.chat.enabled} 约束：
 * 只要 api-key 已配置，Files/Tools 等接口即可用。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.deepseek")
public class DeepseekProperties {

    /** 官方服务地址 */
    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com";

    /** 基础地址，各接口按自身需要拼接 {@code /files}、{@code /v1/tools/*}、{@code /beta/completions} 等路径 */
    private String baseUrl = DEFAULT_BASE_URL;

    /** API Key，为空时接口不可用 */
    private String apiKey = "";

    /** 连接超时 */
    private Duration connectTimeout = Duration.ofSeconds(10);

    /**
     * 读取超时。所有直连接口共用同一个 RestClient，因此默认值需覆盖最慢的接口
     * （OCR：上传 ≤120 s + 识别，官方总时长 ≤180 s）；TTS 单次最长 30 分钟音频为流式透传，
     * 读取超时作用于两次数据块之间的间隔而非总时长。
     */
    private Duration readTimeout = Duration.ofSeconds(180);
}
