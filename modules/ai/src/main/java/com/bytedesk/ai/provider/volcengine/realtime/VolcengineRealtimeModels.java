/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.realtime;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 豆包端到端实时语音 Realtime 协议 DTO（Seeduplex 全双工 + Seed-Realtime 音视频通话共用）。
 *
 * <p>协议为纯 JSON 文本帧、一帧一事件，由顶层 {@code type} 路由。字段名与官方文档一致（snake_case），
 * 便于直接透传 / 校验。专有能力（ASR / TTS / Dialog）收敛在 {@code session.extension}。</p>
 *
 * https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version
 * https://docs.volcengine.com/docs/doubao-voice/seedrealtime
 */
public final class VolcengineRealtimeModels {

    private VolcengineRealtimeModels() {
    }

    // ────────────────────────────── 上行事件 ──────────────────────────────

    /** {@code session.create} / {@code session.update}：创建或更新会话（全量覆盖）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime session.create / session.update event")
    public static class SessionEvent {

        /** {@code session.create} 或 {@code session.update} */
        private String type;

        private String eventId;

        private Session session;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** 会话配置：{@code session.model} 固定，Seeduplex {@code 1.2.6.1}，Seed-Realtime {@code 1.3.0.0}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime session configuration")
    public static class Session {

        /** 原 dialog id，接续历史对话时传入 */
        private String id;

        /** 模型版本，固定值 */
        private String model;

        /** 系统提示词；与模型内部 SP + 对话历史 + FC 结果合计 ≤ 64K tokens */
        private String instructions;

        private Audio audio;

        /** Function Calling 工具定义（标准 JSON Schema） */
        private List<Map<String, Object>> tools;

        /** 模型透传参数（asr / tts / dialog / video） */
        private Map<String, Object> extension;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime audio input / output configuration")
    public static class Audio {

        private AudioInput input;

        private AudioOutput output;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime audio input")
    public static class AudioInput {

        private AudioFormat format;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime audio output")
    public static class AudioOutput {

        private AudioFormat format;

        /** 音色 ID，见官方音色列表；也支持复刻音色 */
        private String voice;

        /** 语速 [-50, 100]，0 不调整；-50 为 0.5 倍速，100 为 2.0 倍速 */
        private Integer speed;

        /** 音量 [-50, 100]，0 不调整 */
        private Integer loudness;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime audio format")
    public static class AudioFormat {

        /** 输入：{@code pcm} / {@code speech_opus}；输出：{@code pcm} / {@code pcm_s16le} / {@code ogg_opus} */
        private String type;

        /** 输入仅支持 16000；输出仅支持 24000（Hz） */
        private Integer rate;
    }

    /** {@code input_audio_buffer.append}：发送音频流（Base64 PCM，建议 20ms / 包 = 640 字节）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime input_audio_buffer.append event")
    public static class InputAudioAppendEvent {

        private String type;

        private String eventId;

        /** Base64 编码音频数据 */
        private String audio;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** {@code input_image_buffer.append}（仅 Seed-Realtime）：发送视频帧 / 图片，≤ 2 FPS。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime input_image_buffer.append event (Seed-Realtime only)")
    public static class InputImageAppendEvent {

        private String type;

        private String eventId;

        /** Base64 编码图片，格式须与 {@code session.video.frame_format} 一致（PNG / JPEG） */
        private String image;

        /** 客户端自增帧标识（可选） */
        private String frameId;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("frame_id")
        public String getFrameId() {
            return frameId;
        }

        @JsonProperty("frame_id")
        public void setFrameId(String frameId) {
            this.frameId = frameId;
        }
    }

    /** 简单上行事件：{@code type} + 可选 {@code event_id}（commit / cancel / close / mute / 打招呼等）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime simple client event (type + optional event_id)")
    public static class SimpleEvent {

        private String type;

        private String eventId;

        /** {@code speech_text_buffer.commit} / replacement 使用 */
        private String text;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** 对话上下文条目（{@code message} 或 {@code tool} 结果）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime conversation item")
    public static class ConversationItem {

        /** 自定义上下文 id；更新 / 查询 / 删除时为目标条目 id */
        private String id;

        /** {@code message}（上下文）或 {@code function_call} */
        private String type;

        /** {@code user} / {@code assistant} / {@code tool} */
        private String role;

        /** 函数调用唯一标识；回传结果时须与下行 {@code call_id} 一致 */
        private String callId;

        private List<ContentPart> content;

        /** 上下文时间戳；须全部携带（严格递增）或全部不携带 */
        private Long timestamp;

        @JsonProperty("call_id")
        public String getCallId() {
            return callId;
        }

        @JsonProperty("call_id")
        public void setCallId(String callId) {
            this.callId = callId;
        }
    }

    /** 内容片段：{@code input_text}（上下文 / FC 结果）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime content part")
    public static class ContentPart {

        private String type;

        private String text;
    }

    /** {@code conversation.item.create / update / retrieve / delete}：上下文管理 & FC 结果回传。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime conversation.item.* event")
    public static class ConversationEvent {

        private String type;

        private String eventId;

        private List<ConversationItem> items;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    // ────────────────────────────── 下行事件 ──────────────────────────────

    /** 客户端播放状态机（Seed-Realtime 由 response.* 驱动；Seeduplex 由 ASR completed / audio done 驱动）。 */
    public enum PlaybackState {
        /** 聆听态 */
        LISTENING,
        /** 播报态 */
        SPEAKING
    }

    /** {@code session.created} / {@code session.updated} / {@code session.closed}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime session lifecycle server event")
    public static class SessionAckEvent {

        private String type;

        private String eventId;

        /** {@code session.created} 时返回的会话 id（原 dialog id），可用于接续历史对话 */
        private String sessionId;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("session_id")
        public String getSessionId() {
            return sessionId;
        }

        @JsonProperty("session_id")
        public void setSessionId(String sessionId) {
            this.sessionId = sessionId;
        }
    }

    /** ASR 下行：{@code conversation.item.input_audio_transcription.started / delta / completed / failed}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime ASR transcription server event")
    public static class TranscriptionEvent {

        private String type;

        private String eventId;

        private String itemId;

        private Integer contentIndex;

        /** started 时为空串；delta 为流式增量文本 */
        private String delta;

        /** completed 为整句识别文本 */
        private String transcript;

        private RealtimeError error;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("item_id")
        public String getItemId() {
            return itemId;
        }

        @JsonProperty("item_id")
        public void setItemId(String itemId) {
            this.itemId = itemId;
        }

        @JsonProperty("content_index")
        public Integer getContentIndex() {
            return contentIndex;
        }

        @JsonProperty("content_index")
        public void setContentIndex(Integer contentIndex) {
            this.contentIndex = contentIndex;
        }
    }

    /** 模型回复文本：{@code response.output_text.delta / done}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime response.output_text server event")
    public static class OutputTextEvent {

        private String type;

        private String eventId;

        private String questionId;

        private String responseId;

        /** delta 为流式增量文本 */
        private String delta;

        /** done 为完整回复文本 */
        private String text;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("question_id")
        public String getQuestionId() {
            return questionId;
        }

        @JsonProperty("question_id")
        public void setQuestionId(String questionId) {
            this.questionId = questionId;
        }

        @JsonProperty("response_id")
        public String getResponseId() {
            return responseId;
        }

        @JsonProperty("response_id")
        public void setResponseId(String responseId) {
            this.responseId = responseId;
        }
    }

    /** TTS 下行：{@code response.output_audio.started / delta / done}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime response.output_audio server event")
    public static class OutputAudioEvent {

        private String type;

        private String eventId;

        private String questionId;

        private String responseId;

        /** started 时为 TTS 类型（如 {@code chat_tts_text}）；可能为空串 */
        private String ttsType;

        /** delta 为 Base64 编码音频数据块 */
        private String delta;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("question_id")
        public String getQuestionId() {
            return questionId;
        }

        @JsonProperty("question_id")
        public void setQuestionId(String questionId) {
            this.questionId = questionId;
        }

        @JsonProperty("response_id")
        public String getResponseId() {
            return responseId;
        }

        @JsonProperty("response_id")
        public void setResponseId(String responseId) {
            this.responseId = responseId;
        }

        @JsonProperty("tts_type")
        public String getTtsType() {
            return ttsType;
        }

        @JsonProperty("tts_type")
        public void setTtsType(String ttsType) {
            this.ttsType = ttsType;
        }
    }

    /** Response 状态（Seed-Realtime 1.3.0.0 核心）：{@code response.created / done / canceled}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime response status server event (created / done / canceled)")
    public static class ResponseStatusEvent {

        private String type;

        private String eventId;

        private String responseId;

        /** done 时的用量统计 */
        private Map<String, Object> usage;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        @JsonProperty("response_id")
        public String getResponseId() {
            return responseId;
        }

        @JsonProperty("response_id")
        public void setResponseId(String responseId) {
            this.responseId = responseId;
        }
    }

    /** Function Calling：{@code response.function_call_arguments.done}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime response.function_call_arguments.done server event")
    public static class FunctionCallEvent {

        private String type;

        private String eventId;

        private List<FunctionCall> items;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** 单个函数调用：{@code call_id} + {@code name} + {@code arguments}（JSON 字符串）。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime function call")
    public static class FunctionCall {

        private String id;

        private String type;

        private String callId;

        private String name;

        /** 已生成好的参数，JSON 字符串 */
        private String arguments;

        @JsonProperty("call_id")
        public String getCallId() {
            return callId;
        }

        @JsonProperty("call_id")
        public void setCallId(String callId) {
            this.callId = callId;
        }
    }

    /** 上下文 ack：{@code conversation.item.added / retrieved / deleted}。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime conversation.item.* ack server event")
    public static class ConversationAckEvent {

        private String type;

        private String eventId;

        private List<ConversationItem> items;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** {@code input_audio_buffer.committed}：强制判停 ack。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime input_audio_buffer.committed server event")
    public static class CommittedEvent {

        private String type;

        private String eventId;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }

    /** {@code error}：错误事件，错误码见接入必读。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime error event / error detail")
    public static class RealtimeError {

        /** 错误类型，如 {@code transcription_error} */
        private String type;

        /** 错误码，如 {@code audio_unintelligible} / 55000001 */
        private String code;

        private String message;

        private String param;
    }

    /** 统一服务端事件信封：按 {@code type} 解析到具体 DTO，并附带桥接侧推导的播放状态。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime server event envelope")
    public static class ServerEvent {

        private String type;

        private String eventId;

        private SessionAckEvent session;

        private TranscriptionEvent transcription;

        private OutputTextEvent outputText;

        private OutputAudioEvent outputAudio;

        private ResponseStatusEvent response;

        private FunctionCallEvent functionCall;

        private ConversationAckEvent conversation;

        private CommittedEvent committed;

        private RealtimeError error;

        /** 桥接推导的客户端播放状态；对非状态切换事件为 {@code null} */
        private PlaybackState playbackState;

        @JsonProperty("event_id")
        public String getEventId() {
            return eventId;
        }

        @JsonProperty("event_id")
        public void setEventId(String eventId) {
            this.eventId = eventId;
        }
    }
}
