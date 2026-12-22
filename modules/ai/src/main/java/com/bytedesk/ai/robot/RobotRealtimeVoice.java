/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-21
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.robot;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工作组实时语音（TtsRealtime）机器人级配置。
 *
 * 注意：realtimeVoice 是嵌入对象名（与分机侧 voiceSettings 对称），音色字段是 voice。
 * 字段命名与默认值沿用 ExtensionSettingsVoiceEntity（realtimeModel / realtimeVoice），
 * 避免同一概念在机器人级与分机级出现两套名字。
 */
@Embeddable
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RobotRealtimeVoice {

    /** 默认上游模型（qwen realtime），与分机侧保持一致 */
    public static final String DEFAULT_MODEL = "qwen-audio-3.0-realtime-plus";

    /** 默认音色（龙小倩），与分机侧保持一致 */
    public static final String DEFAULT_VOICE = "longanqian";

    /** 默认交互模式：服务端 VAD */
    public static final String DEFAULT_TURN_DETECTION = "server_vad";

    /** 已验证的交互模式协议值（小写），与前端 TURN_MODE_OPTIONS 的 value 对齐 */
    public static final String TURN_DETECTION_SERVER_VAD = "server_vad";
    public static final String TURN_DETECTION_SMART_TURN = "smart_turn";
    public static final String TURN_DETECTION_MANUAL = "manual";

    /**
     * 是否启用工作组实时语音。
     * 三态设计：null 表示"未提供"（旧客户端遗漏字段 / 历史行 NULL），merge 时保留原值；
     * false 为显式关闭；true 为开启。因此本字段故意不加 @Builder.Default，读取一律走 isEnabledSafe()。
     * 存量机器人由迁移回填为 true 保留原入口能力；升级后新建机器人默认 null→视为关闭，须管理员显式开启。
     */
    @Column(name = "is_llm_realtime_enabled")
    private Boolean enabled;

    /**
     * 上游实时模型。null 表示"未提供"（merge 保留原值），读取走 getModelSafe()。
     * 不加 @Builder.Default：否则旧客户端传空对象 {} 会被当作显式设为默认模型，覆盖已保存配置。
     */
    @Column(name = "llm_realtime_model", length = 128)
    private String model;

    /**
     * 音色。null 表示"未提供"，读取走 getVoiceSafe()。
     */
    @Column(name = "llm_realtime_voice", length = 128)
    private String voice;

    /**
     * 交互模式：server_vad / smart_turn / manual（小写协议值）。
     * 存储与 API 均使用小写字符串而非枚举，避免默认大写枚举序列化与前端不一致。
     * null 表示"未提供"，读取走 getTurnDetectionSafe()。
     */
    @Column(name = "llm_realtime_turn_detection", length = 32)
    private String turnDetection;

    /**
     * 安全读取开关：JPA 从数据库加载历史行时直接反射赋值，@Builder.Default 不生效，
     * 列为 NULL 时此处按“未启用”处理。
     */
    public boolean isEnabledSafe() {
        return Boolean.TRUE.equals(enabled);
    }

    /** 安全读取模型：历史行为 NULL 时回退默认模型 */
    public String getModelSafe() {
        return model != null && !model.isBlank() ? model : DEFAULT_MODEL;
    }

    /** 安全读取音色：历史行为 NULL 时回退默认音色 */
    public String getVoiceSafe() {
        return voice != null && !voice.isBlank() ? voice : DEFAULT_VOICE;
    }

    /** 安全读取交互模式：历史行为 NULL 或非法值时回退默认模式 */
    public String getTurnDetectionSafe() {
        return isSupportedTurnDetection(turnDetection) ? turnDetection : DEFAULT_TURN_DETECTION;
    }

    public static boolean isSupportedTurnDetection(String value) {
        return TURN_DETECTION_SERVER_VAD.equals(value) || TURN_DETECTION_SMART_TURN.equals(value)
                || TURN_DETECTION_MANUAL.equals(value);
    }

    public static boolean isSupportedModel(String value) {
        return DEFAULT_MODEL.equals(value) || "qwen-audio-3.0-realtime-flash".equals(value);
    }

    public static boolean isSupportedVoice(String value) {
        return DEFAULT_VOICE.equals(value) || "longanlingxin".equals(value) || "longanlingxi".equals(value)
                || "longanxiaoxin".equals(value) || "longanlufeng".equals(value);
    }

    /**
     * 将当前配置规范化为非空对象：嵌入对象整体为 null（历史行全 NULL）时新建默认实例，
     * 各字段为 NULL 时回退默认值。用于 API 响应与中继读取。
     */
    public static RobotRealtimeVoice normalize(RobotRealtimeVoice source) {
        RobotRealtimeVoice base = source != null ? source : RobotRealtimeVoice.builder().build();
        return RobotRealtimeVoice.builder()
                .enabled(Boolean.TRUE.equals(base.enabled))
                .model(base.getModelSafe())
                .voice(base.getVoiceSafe())
                .turnDetection(base.getTurnDetectionSafe())
                .build();
    }

    /**
     * 合并语义：请求中的 realtimeVoice 为 null 表示“字段未提供”，保留原配置；
     * 否则逐字段覆盖，子字段为 null 时保留原值（显式关闭须传 enabled=false）。
     */
    public static RobotRealtimeVoice merge(RobotRealtimeVoice existing, RobotRealtimeVoice incoming) {
        if (incoming == null) {
            return normalize(existing);
        }
        RobotRealtimeVoice base = normalize(existing);
        return RobotRealtimeVoice.builder()
                .enabled(incoming.enabled != null ? incoming.enabled : base.enabled)
                .model(incoming.model != null && !incoming.model.isBlank() ? incoming.model : base.model)
                .voice(incoming.voice != null && !incoming.voice.isBlank() ? incoming.voice : base.voice)
                .turnDetection(incoming.turnDetection != null && !incoming.turnDetection.isBlank()
                        ? incoming.turnDetection : base.turnDetection)
                .build();
    }

    /**
     * 校验配置是否可用于建连：开关开启、模型/音色/模式均在白名单内。
     * 返回 null 表示合法，否则返回错误原因。
     */
    public String validate() {
        if (!isEnabledSafe()) {
            return "realtime voice disabled";
        }
        if (!isSupportedModel(getModelSafe())) {
            return "unsupported realtime model: " + model;
        }
        if (!isSupportedVoice(getVoiceSafe())) {
            return "unsupported realtime voice: " + voice;
        }
        if (!isSupportedTurnDetection(getTurnDetectionSafe())) {
            return "unsupported turn detection: " + turnDetection;
        }
        return null;
    }
}
