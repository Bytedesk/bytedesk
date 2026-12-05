/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights to use the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 *
 */
package com.bytedesk.ai.springai.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.bytedesk.ai.springai.observability.LangfuseContentObservationFilter;

import lombok.extern.slf4j.Slf4j;

/**
 * Langfuse 观测配置（规划 2026-11-30 §3.2 / Q6）。
 *
 * <p>两个独立开关（默认均 false，定义在 properties/&lt;profile&gt;/langfuse.properties）：</p>
 * <ul>
 *   <li>{@code bytedesk.langfuse.enabled}：Langfuse 导出总开关，仅作语义标记，
 *       实际 OTLP 导出由 management.opentelemetry.* 控制；</li>
 *   <li>{@code bytedesk.langfuse.content-enabled}：仅在 enabled=true 时生效，
 *       注册 {@link LangfuseContentObservationFilter} 向 span 追加 prompt/completion/tool 内容。</li>
 * </ul>
 *
 * <p>{@code content-enabled=true} 而 {@code enabled=false} 为无效组合：启动时 WARN 明确提示，
 * 不隐式导出内容。</p>
 */
@Slf4j
@Configuration
public class LangfuseObservabilityConfig {

    static final String ENABLED_PROPERTY = "bytedesk.langfuse.enabled";
    static final String CONTENT_ENABLED_PROPERTY = "bytedesk.langfuse.content-enabled";

    public LangfuseObservabilityConfig(Environment environment) {
        boolean enabled = environment.getProperty(ENABLED_PROPERTY, Boolean.class, false);
        boolean contentEnabled = environment.getProperty(CONTENT_ENABLED_PROPERTY, Boolean.class, false);
        if (contentEnabled && !enabled) {
            log.warn("{}=true 但 {}=false：内容开关无效，未注册内容过滤器（避免在未授权导出时泄漏 prompt/completion）",
                    CONTENT_ENABLED_PROPERTY, ENABLED_PROPERTY);
        }
        if (enabled && contentEnabled) {
            log.warn("Langfuse 内容导出已开启：prompt/completion/tool 内容将随当前 tracing 管道的所有 exporter 导出，"
                    + "请确认已完成数据授权并设置保留期");
        }
    }

    /**
     * 仅在 enabled 与 content-enabled 同时为 true 时注册；Boot 自动收集 ObservationFilter bean 到统一 Registry。
     */
    @Bean
    @ConditionalOnExpression("${bytedesk.langfuse.enabled:false} and ${bytedesk.langfuse.content-enabled:false}")
    public LangfuseContentObservationFilter langfuseContentObservationFilter() {
        return new LangfuseContentObservationFilter();
    }
}
