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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.Audio;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.AudioFormat;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.AudioInput;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.AudioOutput;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.PlaybackState;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.Session;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.SessionAckEvent;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.SessionEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.extern.slf4j.Slf4j;

/**
 * 豆包端到端实时语音（Seeduplex / Seed-Realtime）Realtime 服务。
 *
 * <p>负责与协议相关的<b>纯逻辑</b>部分（不建立网络连接）：会话配置构造、客户端事件校验、
 * 下行事件解析与播放状态推导、错误码映射。WebSocket 收发见
 * {@link VolcengineRealtimeWebSocketHandler}。</p>
 *
 * <h2>两种版本</h2>
 * <ul>
 * <li>{@link Kind#SEEDUPLEX}：全双工实时语音 3.0，{@code wss://openspeech.bytedance.com/api/v3/duplex/realtime/dialogue}，
 * {@code model=1.2.6.1}，不支持视频帧；</li>
 * <li>{@link Kind#SEEDREALTIME}：Doubao-Seed-Realtime-1.0 实时音视频通话，{@code wss://openspeech.bytedance.com/api/v3/realtime}，
 * {@code model=1.3.0.0}，新增 {@code input_image_buffer.append}（≤ 2 FPS）、{@code session.video}、
 * {@code extension.dialog.visual_search_config}，以及 {@code response.created} 下行事件。</li>
 * </ul>
 *
 * <h2>播放状态机</h2>
 * Seed-Realtime 的 ASR 事件与客户端状态机<b>完全解耦</b>，播放状态只由 Response 事件驱动：
 * {@code response.created} → SPEAKING；{@code response.canceled} / {@code response.done} → LISTENING。
 * Seeduplex 无 {@code response.created}，以 {@code response.output_audio.started} 进入 SPEAKING，
 * 以 {@code response.output_audio.done} / {@code response.canceled} / {@code response.done} 回到 LISTENING。
 *
 * https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version
 * https://docs.volcengine.com/docs/doubao-voice/seedrealtime
 * https://docs.volcengine.com/docs/doubao-voice/access-must-read
 */
@Slf4j
@Service
public class VolcengineRealtimeService {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** 输入音频采样率（Hz），官方仅支持 16000 */
    public static final int INPUT_RATE = 16000;

    /** 输出音频采样率（Hz），官方仅支持 24000 */
    public static final int OUTPUT_RATE = 24000;

    private static final Set<String> INPUT_FORMATS = Set.of("pcm", "speech_opus");

    private static final Set<String> OUTPUT_FORMATS = Set.of("pcm", "pcm_s16le", "ogg_opus");

    private static final Set<String> DIALECTS = Set.of("dongbei", "sichuan", "shaanxi", "yue", "beijing", "henan",
            "tianjin", "shanghai");

    private static final Set<String> WEBSEARCH_TYPES = Set.of("web_custom_api", "web_global_api");

    /** 每次最多提交 20 轮（40 条）完整 QA */
    public static final int MAX_CONTEXT_ITEMS = 40;

    /** {@code pronunciation_dict.tone} 最多 5000 条 */
    public static final int MAX_PRONUNCIATION_ENTRIES = 5000;

    /** 官方文档示例音色（Vivi 2.0）；也支持方言与唱歌 */
    public static final String DEFAULT_VOICE = "zh_female_vv_jupiter_bigtts";

    /** 会话/版本类型 */
    public enum Kind {
        /** 全双工实时语音 3.0 */
        SEEDUPLEX(VolcengineRealtimeProperties.SEEDUPLEX_MODEL, VolcengineRealtimeProperties.SEEDUPLEX_PATH),
        /** 实时音视频通话 Doubao-Seed-Realtime-1.0 */
        SEEDREALTIME(VolcengineRealtimeProperties.SEEDREALTIME_MODEL, VolcengineRealtimeProperties.SEEDREALTIME_PATH);

        private final String model;

        private final String path;

        Kind(String model, String path) {
            this.model = model;
            this.path = path;
        }

        /** 官方固定模型版本 */
        public String getModel() {
            return model;
        }

        /** 上游 WebSocket 路径 */
        public String getPath() {
            return path;
        }

        /** 是否支持视频帧 / 图片输入 */
        public boolean supportsImageInput() {
            return this == SEEDREALTIME;
        }

        /** 大小写不敏感解析；{@code seed-realtime} / {@code seed_realtime} 视为 seedrealtime */
        public static Kind parse(String value) {
            if (!StringUtils.hasText(value)) {
                return SEEDUPLEX;
            }
            String normalized = value.trim().toLowerCase().replace("-", "").replace("_", "");
            for (Kind kind : values()) {
                if (kind.name().equalsIgnoreCase(normalized)) {
                    return kind;
                }
            }
            throw new IllegalArgumentException("kind must be one of seeduplex, seedrealtime");
        }
    }

    /** 上行事件名 */
    public static final String SESSION_CREATE = "session.create";

    public static final String SESSION_UPDATE = "session.update";

    public static final String SESSION_CLOSE = "session.close";

    public static final String INPUT_AUDIO_APPEND = "input_audio_buffer.append";

    public static final String INPUT_AUDIO_COMMIT = "input_audio_buffer.commit";

    public static final String INPUT_AUDIO_MUTE = "input_audio_mute.commit";

    public static final String INPUT_AUDIO_UNMUTE = "input_audio_unmute.commit";

    public static final String INPUT_IMAGE_APPEND = "input_image_buffer.append";

    public static final String RESPONSE_CANCEL = "response.cancel";

    public static final String SPEECH_TEXT_COMMIT = "speech_text_buffer.commit";

    public static final String SPEECH_TEXT_REPLACEMENT_APPEND = "speech_text_buffer.replacement.append";

    public static final String SPEECH_TEXT_REPLACEMENT_COMMIT = "speech_text_buffer.replacement.commit";

    public static final String CONVERSATION_CREATE = "conversation.item.create";

    public static final String CONVERSATION_UPDATE = "conversation.item.update";

    public static final String CONVERSATION_RETRIEVE = "conversation.item.retrieve";

    public static final String CONVERSATION_DELETE = "conversation.item.delete";

    /** 所有上行事件名（按版本区分视频帧） */
    private static final Set<String> CLIENT_EVENTS_COMMON = Set.of(SESSION_CREATE, SESSION_UPDATE, SESSION_CLOSE,
            INPUT_AUDIO_APPEND, INPUT_AUDIO_COMMIT, INPUT_AUDIO_MUTE, INPUT_AUDIO_UNMUTE, RESPONSE_CANCEL,
            SPEECH_TEXT_COMMIT, SPEECH_TEXT_REPLACEMENT_APPEND, SPEECH_TEXT_REPLACEMENT_COMMIT, CONVERSATION_CREATE,
            CONVERSATION_UPDATE, CONVERSATION_RETRIEVE, CONVERSATION_DELETE);

    // ────────────────────────────── 事件目录 ──────────────────────────────

    /** 指定版本支持的上行事件名（有序） */
    public List<String> clientEvents(Kind kind) {
        List<String> events = new ArrayList<>(CLIENT_EVENTS_COMMON);
        if (kind.supportsImageInput()) {
            events.add(INPUT_IMAGE_APPEND);
        }
        return events;
    }

    /** 下行事件名（有序，两版本共用；Seed-Realtime 额外含 response.created） */
    public List<String> serverEvents(Kind kind) {
        List<String> events = new ArrayList<>(List.of("session.created", "session.updated", "session.closed",
                "input_audio_buffer.committed", "conversation.item.input_audio_transcription.started",
                "conversation.item.input_audio_transcription.delta",
                "conversation.item.input_audio_transcription.completed",
                "conversation.item.input_audio_transcription.failed", "response.output_text.delta",
                "response.output_text.done", "response.output_audio.started", "response.output_audio.delta",
                "response.output_audio.done", "conversation.item.added", "conversation.item.retrieved",
                "conversation.item.deleted", "response.function_call_arguments.done", "response.done",
                "response.canceled", "error"));
        if (kind.supportsImageInput()) {
            events.add(1, "response.created");
        }
        return events;
    }

    // ────────────────────────────── 会话配置构造 ──────────────────────────────

    /** 默认会话配置（16k 单声道 PCM 输入，24k pcm_s16le 输出）。 */
    public SessionEvent buildSessionEvent(Kind kind, String sessionId, String instructions, String voice) {
        return buildSessionEvent(kind, sessionId, instructions, voice, null, null, null, null, null, null);
    }

    /**
     * 构造 {@code session.create} 事件。
     *
     * @param kind              版本
     * @param sessionId         接续历史对话时传入原 dialog id；为空则新建
     * @param instructions      系统提示词（可空）
     * @param voice             音色 ID（必填）
     * @param inputFormat       输入格式 {@code pcm} / {@code speech_opus}，默认 {@code pcm}
     * @param outputFormat      输出格式 {@code pcm} / {@code pcm_s16le} / {@code ogg_opus}，默认 {@code pcm_s16le}
     * @param speed             语速 [-50, 100]，可空
     * @param loudness          音量 [-50, 100]，可空
     * @param tools             Function Calling 工具定义（可空）
     * @param extension         模型透传参数 asr / tts / dialog / video（可空，原样透传）
     */
    public SessionEvent buildSessionEvent(Kind kind, String sessionId, String instructions, String voice,
            String inputFormat, String outputFormat, Integer speed, Integer loudness,
            List<Map<String, Object>> tools, Map<String, Object> extension) {
        Assert.notNull(kind, "kind must not be null");
        Assert.hasText(voice, "voice must not be blank");
        String inFormat = StringUtils.hasText(inputFormat) ? inputFormat.trim() : "pcm";
        String outFormat = StringUtils.hasText(outputFormat) ? outputFormat.trim() : "pcm_s16le";
        Assert.isTrue(INPUT_FORMATS.contains(inFormat), "input format must be one of " + INPUT_FORMATS);
        Assert.isTrue(OUTPUT_FORMATS.contains(outFormat), "output format must be one of " + OUTPUT_FORMATS);
        validateRange("speed", speed, -50, 100);
        validateRange("loudness", loudness, -50, 100);

        SessionEvent event = new SessionEvent();
        event.setType(SESSION_CREATE);
        Session session = new Session();
        if (StringUtils.hasText(sessionId)) {
            session.setId(sessionId.trim());
        }
        session.setModel(kind.getModel());
        if (StringUtils.hasText(instructions)) {
            session.setInstructions(instructions);
        }
        AudioInput input = new AudioInput();
        input.setFormat(AudioFormat.builder().type(inFormat).rate(INPUT_RATE).build());
        AudioOutput output = new AudioOutput();
        output.setFormat(AudioFormat.builder().type(outFormat).rate(OUTPUT_RATE).build());
        output.setVoice(voice.trim());
        output.setSpeed(speed == null ? 0 : speed);
        output.setLoudness(loudness == null ? 0 : loudness);
        session.setAudio(Audio.builder().input(input).output(output).build());
        if (tools != null && !tools.isEmpty()) {
            validateTools(tools);
            session.setTools(tools);
        }
        if (extension != null && !extension.isEmpty()) {
            validateExtension(kind, extension);
            session.setExtension(extension);
        }
        event.setSession(session);
        return event;
    }

    /**
     * 把默认会话配置与客户端自定义 {@code session} 合并（客户端字段优先；{@code model} 始终为版本固定值）。
     */
    public SessionEvent mergeSessionEvent(Kind kind, SessionEvent defaults, JsonNode clientSession) {
        Assert.notNull(kind, "kind must not be null");
        Assert.notNull(defaults, "defaults must not be null");
        if (clientSession == null || clientSession.isNull() || clientSession.isEmpty()) {
            return defaults;
        }
        JsonNode merged = MAPPER.valueToTree(defaults.getSession());
        ObjectNode mergedObject = (ObjectNode) merged;
        deepMerge(mergedObject, clientSession);
        // model 固定单值，不允许客户端改写
        mergedObject.put("model", kind.getModel());
        Session session = MAPPER.convertValue(merged, Session.class);
        validateSession(kind, session);
        SessionEvent event = new SessionEvent();
        event.setType(defaults.getType());
        event.setEventId(defaults.getEventId());
        event.setSession(session);
        return event;
    }

    /** 校验已组装的会话配置（必填、格式、取值范围、extension）。 */
    public void validateSession(Kind kind, Session session) {
        Assert.notNull(kind, "kind must not be null");
        Assert.notNull(session, "session must not be null");
        if (StringUtils.hasText(session.getModel())) {
            Assert.isTrue(kind.getModel().equals(session.getModel()),
                    "session.model must be " + kind.getModel() + " for " + kind.name().toLowerCase());
        }
        if (session.getInstructions() != null && session.getInstructions().length() > 0) {
            // 仅做粗粒度长度保护；官方按 tokens 计（≤ 64K），此处按字符数放宽限制
            Assert.isTrue(session.getInstructions().length() <= 256_000, "instructions is too long");
        }
        Audio audio = session.getAudio();
        Assert.notNull(audio, "session.audio is required");
        Assert.notNull(audio.getInput(), "session.audio.input is required");
        Assert.notNull(audio.getInput().getFormat(), "session.audio.input.format is required");
        Assert.isTrue(StringUtils.hasText(audio.getInput().getFormat().getType())
                && INPUT_FORMATS.contains(audio.getInput().getFormat().getType()),
                "session.audio.input.format.type must be one of " + INPUT_FORMATS);
        Assert.isTrue(audio.getInput().getFormat().getRate() == null
                || audio.getInput().getFormat().getRate() == INPUT_RATE,
                "session.audio.input.format.rate must be " + INPUT_RATE);
        Assert.notNull(audio.getOutput(), "session.audio.output is required");
        Assert.notNull(audio.getOutput().getFormat(), "session.audio.output.format is required");
        Assert.isTrue(StringUtils.hasText(audio.getOutput().getFormat().getType())
                && OUTPUT_FORMATS.contains(audio.getOutput().getFormat().getType()),
                "session.audio.output.format.type must be one of " + OUTPUT_FORMATS);
        Assert.isTrue(audio.getOutput().getFormat().getRate() == null
                || audio.getOutput().getFormat().getRate() == OUTPUT_RATE,
                "session.audio.output.format.rate must be " + OUTPUT_RATE);
        Assert.hasText(audio.getOutput().getVoice(), "session.audio.output.voice is required");
        validateRange("session.audio.output.speed", audio.getOutput().getSpeed(), -50, 100);
        validateRange("session.audio.output.loudness", audio.getOutput().getLoudness(), -50, 100);
        if (session.getTools() != null && !session.getTools().isEmpty()) {
            validateTools(session.getTools());
        }
        if (session.getExtension() != null && !session.getExtension().isEmpty()) {
            validateExtension(kind, session.getExtension());
        }
    }

    // ────────────────────────────── 客户端事件校验 ──────────────────────────────

    /**
     * 校验客户端上行事件：{@code type} 是否为该版本支持的事件、必填字段、取值范围。
     * 返回规范化后的 JSON（保证 {@code type} 存在）。
     */
    public String validateClientEvent(Kind kind, String payload) {
        Assert.notNull(kind, "kind must not be null");
        Assert.hasText(payload, "event payload must not be blank");
        JsonNode root;
        try {
            root = MAPPER.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("event payload is not valid JSON: " + e.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("event payload must be a JSON object");
        }
        String type = root.path("type").asText(null);
        Assert.hasText(type, "event type is required");
        List<String> allowed = clientEvents(kind);
        Assert.isTrue(allowed.contains(type),
                "unsupported client event " + type + " for " + kind.name().toLowerCase()
                        + "; supported: " + allowed);
        switch (type) {
            case SESSION_CREATE, SESSION_UPDATE -> {
                JsonNode sessionNode = root.get("session");
                Assert.isTrue(sessionNode != null && sessionNode.isObject(), "session is required for " + type);
                Session session = MAPPER.convertValue(sessionNode, Session.class);
                validateSession(kind, session);
            }
            case INPUT_AUDIO_APPEND -> {
                String audio = root.path("audio").asText(null);
                Assert.hasText(audio, "audio is required for " + type);
                Assert.isTrue(isBase64(audio), "audio must be Base64 encoded");
            }
            case INPUT_IMAGE_APPEND -> {
                String image = root.path("image").asText(null);
                Assert.hasText(image, "image is required for " + type);
                Assert.isTrue(isBase64(image), "image must be Base64 encoded");
            }
            case SPEECH_TEXT_COMMIT, SPEECH_TEXT_REPLACEMENT_APPEND -> Assert.hasText(root.path("text").asText(null),
                    "text is required for " + type);
            case CONVERSATION_CREATE, CONVERSATION_UPDATE -> validateConversationItems(type, root.get("items"));
            case CONVERSATION_RETRIEVE, CONVERSATION_DELETE -> validateItemIds(type, root.get("items"));
            default -> {
                // session.close / commit / mute / unmute / cancel / replacement.commit 无额外必填字段
            }
        }
        return payload;
    }

    // ────────────────────────────── 下行事件解析 ──────────────────────────────

    /**
     * 解析服务端下行事件为统一信封，并推导桥接侧播放状态（见类注释状态机）。
     * 未知 {@code type} 不抛异常，原样返回 {@code type} 以便上层透传。
     */
    public VolcengineRealtimeModels.ServerEvent parseServerEvent(Kind kind, String payload, PlaybackState current) {
        Assert.notNull(kind, "kind must not be null");
        Assert.hasText(payload, "server event payload must not be blank");
        JsonNode root;
        try {
            root = MAPPER.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("server event is not valid JSON: " + e.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("server event must be a JSON object");
        }
        String type = root.path("type").asText("");
        VolcengineRealtimeModels.ServerEvent event = new VolcengineRealtimeModels.ServerEvent();
        event.setType(type);
        event.setEventId(root.path("event_id").asText(null));
        PlaybackState next = current;
        switch (type) {
            case "session.created", "session.updated", "session.closed" -> event.setSession(
                    MAPPER.convertValue(root, SessionAckEventHolder.class).toEvent());
            case "input_audio_buffer.committed" -> event.setCommitted(MAPPER.convertValue(root,
                    VolcengineRealtimeModels.CommittedEvent.class));
            case "conversation.item.input_audio_transcription.started",
                 "conversation.item.input_audio_transcription.delta",
                 "conversation.item.input_audio_transcription.completed",
                 "conversation.item.input_audio_transcription.failed" -> event.setTranscription(
                    MAPPER.convertValue(root, VolcengineRealtimeModels.TranscriptionEvent.class));
            case "response.output_text.delta", "response.output_text.done" -> event.setOutputText(
                    MAPPER.convertValue(root, VolcengineRealtimeModels.OutputTextEvent.class));
            case "response.output_audio.started" -> {
                event.setOutputAudio(MAPPER.convertValue(root, VolcengineRealtimeModels.OutputAudioEvent.class));
                if (!kind.supportsImageInput()) {
                    next = PlaybackState.SPEAKING;
                }
            }
            case "response.output_audio.delta" -> event.setOutputAudio(
                    MAPPER.convertValue(root, VolcengineRealtimeModels.OutputAudioEvent.class));
            case "response.output_audio.done" -> {
                event.setOutputAudio(MAPPER.convertValue(root, VolcengineRealtimeModels.OutputAudioEvent.class));
                if (!kind.supportsImageInput()) {
                    next = PlaybackState.LISTENING;
                }
            }
            case "response.created" -> {
                event.setResponse(MAPPER.convertValue(root, VolcengineRealtimeModels.ResponseStatusEvent.class));
                next = PlaybackState.SPEAKING;
            }
            case "response.done", "response.canceled" -> {
                event.setResponse(MAPPER.convertValue(root, VolcengineRealtimeModels.ResponseStatusEvent.class));
                next = PlaybackState.LISTENING;
            }
            case "response.function_call_arguments.done" -> event.setFunctionCall(
                    MAPPER.convertValue(root, VolcengineRealtimeModels.FunctionCallEvent.class));
            case "conversation.item.added", "conversation.item.retrieved", "conversation.item.deleted" -> event
                    .setConversation(MAPPER.convertValue(root, VolcengineRealtimeModels.ConversationAckEvent.class));
            case "error" -> {
                JsonNode error = root.get("error");
                event.setError(error != null && error.isObject() ? MAPPER.convertValue(error,
                        VolcengineRealtimeModels.RealtimeError.class) : null);
                log.warn("Volcengine realtime upstream error: code={} message={}",
                        event.getError() == null ? null : event.getError().getCode(),
                        event.getError() == null ? root.toString() : event.getError().getMessage());
            }
            default -> {
                // 未知事件原样透传，不中断会话
            }
        }
        if (next != current) {
            event.setPlaybackState(next);
        }
        return event;
    }

    /** 便于把整棵 JSON 转为 SessionAckEvent（session.id 位于嵌套 session 节点）。 */
    private static final class SessionAckEventHolder {

        public String event_id;

        public JsonNode session;

        SessionAckEvent toEvent() {
            SessionAckEvent e = new SessionAckEvent();
            e.setEventId(event_id);
            e.setSessionId(session == null ? null : session.path("id").asText(null));
            return e;
        }
    }

    /**
     * 客户端是否应主动重连：服务端 5xx 类错误（见接入必读错误码：5xxxxxxx / 50700000 / 52000022 / 52000035）
     * 统一重连；鉴权 / 参数类（4xx）不应重试。
     */
    public boolean shouldReconnect(String errorCode) {
        if (!StringUtils.hasText(errorCode)) {
            return false;
        }
        String code = errorCode.trim();
        return code.startsWith("5");
    }

    /** 错误码 → 处理建议（接入必读-错误码说明）。 */
    public String describeError(String errorCode) {
        if (errorCode == null) {
            return "unknown error";
        }
        return switch (errorCode) {
            case "42000020" -> "volc_websearch_bot_id / volc_websearch_api_key is required";
            case "45000003" -> "abnormal silence: no interaction for over 10 minutes, connection released";
            case "50000000" -> "audio query error (model inference); check speaking_style / system_role for invalid characters";
            case "55000001" -> "server error: ContextCanceled means session.close was not sent before disconnect; "
                    + "ClientError:InvalidSpeaker means invalid voice name; ExceededConcurrentDurationLimit means concurrency exceeded";
            case "50700000" -> "stream recv timeout (model inference timeout)";
            case "52000022" -> "audio chat error (model inference)";
            case "52000035" -> "s2s query connect error (model inference)";
            case "40000010" -> "empty conversation deleted messages";
            default -> "volcengine realtime error " + errorCode;
        };
    }

    // ────────────────────────────── 上游地址 ──────────────────────────────

    /** 上游 WebSocket 地址：{@code baseUrl}（指向 /api/v3 这一级，可 http(s) 或 ws(s)）+ 版本路径。 */
    public String upstreamUrl(Kind kind, String configuredBaseUrl) {
        Assert.notNull(kind, "kind must not be null");
        String base = StringUtils.hasText(configuredBaseUrl) ? configuredBaseUrl.trim()
                : VolcengineRealtimeProperties.DEFAULT_BASE_URL;
        if (base.startsWith("https://")) {
            base = "wss://" + base.substring("https://".length());
        } else if (base.startsWith("http://")) {
            base = "ws://" + base.substring("http://".length());
        } else if (!base.startsWith("ws://") && !base.startsWith("wss://")) {
            throw new IllegalArgumentException("base-url must start with http(s):// or ws(s)://");
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        // 允许配置到 .../api/v3/xxx 这种完整路径（按 /api/v3 截断，再拼版本路径）
        int apiIdx = base.indexOf("/api/v3");
        if (apiIdx >= 0) {
            base = base.substring(0, apiIdx);
        }
        return base + kind.getPath();
    }

    // ────────────────────────────── 内部校验 ──────────────────────────────

    private static void validateRange(String name, Integer value, int min, int max) {
        if (value != null) {
            Assert.isTrue(value >= min && value <= max, name + " must be in [" + min + ", " + max + "]");
        }
    }

    /**
     * 递归合并客户端 {@code session} 覆盖默认值：对象逐字段合并（而非整体替换），
     * 避免客户端只传 {@code audio.output.voice} 时把默认的 {@code audio.input} 一并丢掉；数组 / 标量直接覆盖。
     */
    private static void deepMerge(ObjectNode target, JsonNode overlay) {
        for (Map.Entry<String, JsonNode> field : overlay.properties()) {
            JsonNode existing = target.get(field.getKey());
            if (existing != null && existing.isObject() && field.getValue().isObject()) {
                deepMerge((ObjectNode) existing, field.getValue());
            } else {
                target.set(field.getKey(), field.getValue());
            }
        }
    }

    private static void validateTools(List<Map<String, Object>> tools) {
        for (int i = 0; i < tools.size(); i++) {
            Map<String, Object> tool = tools.get(i);
            if (tool == null) {
                throw new IllegalArgumentException("tools[" + i + "] must not be null");
            }
            Assert.isTrue("function".equals(tool.get("type")), "tools[" + i + "].type must be function");
            Assert.isTrue(StringUtils.hasText(String.valueOf(tool.get("name"))), "tools[" + i + "].name is required");
            Assert.isTrue(tool.get("parameters") instanceof Map, "tools[" + i + "].parameters must be an object");
        }
    }

    private static void validateExtension(Kind kind, Map<String, Object> extension) {
        Object asr = extension.get("asr");
        if (asr instanceof Map<?, ?> asrMap) {
            Object extra = asrMap.get("extra");
            if (extra instanceof Map<?, ?> extraMap) {
                Object context = extraMap.get("context");
                if (context instanceof Map<?, ?> contextMap && contextMap.get("hotwords") instanceof List<?> hotwords) {
                    for (int i = 0; i < hotwords.size(); i++) {
                        Assert.isTrue(hotwords.get(i) instanceof Map<?, ?> hw && StringUtils.hasText(String.valueOf(hw.get("word"))),
                                "extension.asr.extra.context.hotwords[" + i + "].word is required");
                    }
                }
            }
        }
        Object tts = extension.get("tts");
        if (tts instanceof Map<?, ?> ttsMap && ttsMap.get("extra") instanceof Map<?, ?> ttsExtra) {
            if (ttsExtra.get("explicit_dialect") != null) {
                Assert.isTrue(DIALECTS.contains(String.valueOf(ttsExtra.get("explicit_dialect"))),
                        "extension.tts.extra.explicit_dialect must be one of " + DIALECTS);
            }
            Object parenthesis = ttsExtra.get("max_length_to_filter_parenthesis");
            if (parenthesis instanceof Number n) {
                Assert.isTrue(n.intValue() >= 0 && n.intValue() <= 100,
                        "extension.tts.extra.max_length_to_filter_parenthesis must be in [0, 100]");
            }
            if (ttsExtra.get("pronunciation_dict") instanceof Map<?, ?> pd && pd.get("tone") instanceof List<?> tones) {
                Assert.isTrue(tones.size() <= MAX_PRONUNCIATION_ENTRIES,
                        "extension.tts.extra.pronunciation_dict.tone supports at most " + MAX_PRONUNCIATION_ENTRIES);
                for (int i = 0; i < tones.size(); i++) {
                    String rule = String.valueOf(tones.get(i));
                    Assert.isTrue(rule.contains("/"), "pronunciation_dict.tone[" + i + "] must be 原词/修正内容");
                    String original = rule.substring(0, rule.indexOf('/'));
                    Assert.isTrue(!original.isBlank() && original.length() <= 9 && !original.contains(" "),
                            "pronunciation_dict.tone[" + i + "] 原词 must be 1-9 chars without spaces");
                }
            }
        }
        Object dialog = extension.get("dialog");
        if (dialog instanceof Map<?, ?> dialogMap) {
            Object websearchType = dialogMap.get("volc_websearch_type");
            if (websearchType != null) {
                Assert.isTrue(WEBSEARCH_TYPES.contains(String.valueOf(websearchType)),
                        "extension.dialog.volc_websearch_type must be one of " + WEBSEARCH_TYPES);
            }
            if (Boolean.TRUE.equals(dialogMap.get("enable_volc_websearch"))) {
                Object websearchKey = dialogMap.get("volc_websearch_api_key");
                Assert.isTrue(websearchKey instanceof String key && StringUtils.hasText(key),
                        "extension.dialog.volc_websearch_api_key is required when enable_volc_websearch is true");
            }
            if (dialogMap.get("dialog_context") instanceof List<?> ctx) {
                Assert.isTrue(ctx.size() <= MAX_CONTEXT_ITEMS,
                        "extension.dialog.dialog_context supports at most " + MAX_CONTEXT_ITEMS + " items");
                validateContextRoles(ctx);
            }
        }
        if (extension.containsKey("video")) {
            Assert.isTrue(kind.supportsImageInput(), "session.video is only supported by seedrealtime");
            if (extension.get("video") instanceof Map<?, ?> video) {
                Object frameFormat = video.get("frame_format");
                if (frameFormat != null) {
                    String ff = String.valueOf(frameFormat);
                    Assert.isTrue("PNG".equals(ff) || "JPEG".equals(ff), "session.video.frame_format must be PNG or JPEG");
                }
            }
        }
        if (dialog instanceof Map<?, ?> dm && dm.get("visual_search_config") != null) {
            Assert.isTrue(kind.supportsImageInput(), "extension.dialog.visual_search_config is only supported by seedrealtime");
        }
    }

    private static void validateContextRoles(List<?> ctx) {
        // 须按 user / assistant 成对提交
        for (int i = 0; i < ctx.size(); i++) {
            Assert.isTrue(ctx.get(i) instanceof Map<?, ?>, "dialog_context[" + i + "] must be an object");
            String role = String.valueOf(((Map<?, ?>) ctx.get(i)).get("role"));
            String expected = i % 2 == 0 ? "user" : "assistant";
            Assert.isTrue(expected.equals(role), "dialog_context must alternate user / assistant; index " + i + " should be " + expected);
        }
    }

    private static void validateConversationItems(String type, JsonNode items) {
        if (items == null || !items.isArray() || items.isEmpty()) {
            throw new IllegalArgumentException("items is required for " + type);
        }
        Assert.isTrue(items.size() <= MAX_CONTEXT_ITEMS, "items supports at most " + MAX_CONTEXT_ITEMS + " per request");
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            Assert.isTrue(item.isObject(), "items[" + i + "] must be an object");
            String role = item.path("role").asText("");
            Assert.isTrue(StringUtils.hasText(role), "items[" + i + "].role is required");
            if ("tool".equals(role)) {
                Assert.isTrue(StringUtils.hasText(item.path("call_id").asText(null)),
                        "items[" + i + "].call_id is required when role is tool (function call result)");
                JsonNode content = item.get("content");
                Assert.isTrue(content != null && content.isArray() && content.size() > 0,
                        "items[" + i + "].content is required when role is tool");
            } else {
                Assert.isTrue("user".equals(role) || "assistant".equals(role),
                        "items[" + i + "].role must be user, assistant or tool");
            }
        }
    }

    private static void validateItemIds(String type, JsonNode items) {
        if (items == null || !items.isArray()) {
            throw new IllegalArgumentException("items is required for " + type);
        }
        for (int i = 0; i < items.size(); i++) {
            Assert.isTrue(StringUtils.hasText(items.get(i).path("id").asText(null)),
                    "items[" + i + "].id is required for " + type);
        }
    }

    private static boolean isBase64(String value) {
        try {
            java.util.Base64.getDecoder().decode(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 构造 FC 结果回传事件（{@code conversation.item.create}，role = tool）。 */
    public String buildToolResultEvent(List<Map<String, Object>> items) {
        Assert.notEmpty(items, "items must not be empty");
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", CONVERSATION_CREATE);
        event.put("items", items);
        return toJson(event);
    }

    /** 构造单个工具结果条目：{@code call_id} + {@code input_text} 内容。 */
    public Map<String, Object> toolResultItem(String callId, String output) {
        Assert.hasText(callId, "call_id must not be blank");
        Assert.notNull(output, "output must not be null");
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("type", "input_text");
        content.put("text", output);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("call_id", callId);
        item.put("role", "tool");
        item.put("content", List.of(content));
        return item;
    }

    public String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("could not serialize event: " + e.getOriginalMessage());
        }
    }
}
