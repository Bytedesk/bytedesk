/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-23 15:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *  Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.system_config.realtime;

/**
 * 实时语音（TtsRealtime）两级配置共享常量。
 *
 * <p>平台级 {@code SystemConfig} 与组织级 {@code OrganizationConfig} 使用相同的 key 字符串，
 * 分别承载平台兜底和组织覆盖；本类集中定义 key、内置默认文案与 properties 键，
 * 避免两级各自维护一份导致漂移。</p>
 */
public final class RealtimeVoiceConfigConsts {

    /** 实时语音 API Key：组织/平台两级均加密存储，独立于通用 TTS 的 ai.tts.apiKey */
    public static final String KEY_API_KEY = "ai.tts.realtime.apiKey";
    /** Qwen-Audio Realtime 上游 WebSocket 地址（不带 ?model=） */
    public static final String KEY_WS_URL = "ai.tts.realtime.wsUrl";
    /** 工作组模式下追加在机器人 prompt 后的语音回答约束 */
    public static final String KEY_INSTRUCTIONS_SUFFIX = "ai.tts.realtime.instructionsSuffix";
    /** 工作组机器人未配置 prompt 时的兜底人设 */
    public static final String KEY_DEFAULT_INSTRUCTIONS = "ai.tts.realtime.defaultInstructions";

    /** 上游地址静态回退 properties 键 */
    public static final String PROPERTY_WS_URL = "bytedesk.ai.tts.realtime.ws-url";
    /** 上游地址静态回退默认值 */
    public static final String DEFAULT_WS_URL = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime";

    /** 上游 host allowlist properties 键（逗号分隔的精确 host 列表） */
    public static final String PROPERTY_ALLOWED_HOSTS = "bytedesk.ai.tts.realtime.allowed-hosts";
    /** allowlist 默认值：仅官方 DashScope host */
    public static final String DEFAULT_ALLOWED_HOST = "dashscope.aliyuncs.com";

    /** API Key 静态回退 properties 键，按顺序尝试 */
    public static final String[] API_KEY_FALLBACK_PROPERTIES = {
            "spring.ai.dashscope.audio.synthesis.api-key",
            "spring.ai.dashscope.api-key",
            "DASHSCOPE_API_KEY"
    };

    /** 语音回答约束内置默认文案（工作组模式） */
    public static final String DEFAULT_INSTRUCTIONS_SUFFIX =
            "\n\n你正在进行实时语音对话。请使用口语化、简洁的中文回答，避免使用 Markdown、列表、代码块或任何无法朗读的符号。回答控制在三句话以内，除非用户明确要求详细说明。";

    /** 工作组默认人设内置默认文案 */
    public static final String DEFAULT_WORKGROUP_INSTRUCTIONS =
            "你是微语智能语音助手，回答简洁友好。请在会话开始时主动向用户打招呼。";

    private RealtimeVoiceConfigConsts() {
    }
}
