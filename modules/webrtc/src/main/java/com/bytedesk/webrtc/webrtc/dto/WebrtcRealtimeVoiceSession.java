/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-23
 * @Description: bytedesk.com https://github.com/bytedesk.com
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is prohibited – see the LICENSE for details.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.webrtc.webrtc.dto;

import java.util.List;

import lombok.Builder;
import lombok.Value;

/**
 * AI 实时语音会话的管理端视图（规划 2026-12-23 §3.5）：
 * 承载 thread.extra 中的配置快照与双路音频状态，以及同 thread 下的人工通话记录（互链）。
 * 不包含任何本地存储路径；音频播放仍须经 /api/v1/webrtc/realtime/audio 鉴权。
 */
@Value
@Builder
public class WebrtcRealtimeVoiceSession {

    private String callUid;

    private String threadUid;

    /** 模型/音色/交互模式快照（JSON 字符串，原样透传给管理端解析） */
    private String realtimeVoiceConfig;

    /** 转写是否完整：上游缺少稳定 item id 或落库失败时为 true */
    private Boolean recordingIncomplete;

    /** 音频归档整体状态：PROCESSING / COMPLETE / PARTIAL / UNAVAILABLE */
    private String audioStatus;

    private Track visitorAudio;

    private Track assistantAudio;

    /** 同一 thread 下 scene=VISITOR_SERVICE 的人工通话记录（已转人工时存在） */
    private List<LinkedCall> linkedCalls;

    /** 单路音频状态；fileName 为空表示该路不可用 */
    @Value
    @Builder
    public static class Track {
        private boolean available;
        private Long durationMs;
        private Integer sampleRate;
        private String format;
        private Long sizeBytes;
        private List<String> missingRanges;
    }

    @Value
    @Builder
    public static class LinkedCall {
        private String callUid;
        private String status;
        private String type;
        private String agentNickname;
        private String startedAt;
        private String endedAt;
    }
}
