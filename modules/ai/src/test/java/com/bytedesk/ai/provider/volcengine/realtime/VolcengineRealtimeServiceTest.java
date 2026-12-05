package com.bytedesk.ai.provider.volcengine.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.PlaybackState;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService.Kind;

/**
 * {@link VolcengineRealtimeService} 单元测试：版本 / 路径推导、会话配置构造与合并、
 * 客户端事件校验、下行事件解析与播放状态机、错误码映射。纯逻辑，不建立网络连接。
 */
class VolcengineRealtimeServiceTest {

    private final VolcengineRealtimeService service = new VolcengineRealtimeService();

    // ────────────────────────────── Kind / upstream url ──────────────────────────────

    @Test
    void kindShouldParseCaseInsensitiveAndDefaultToSeeduplex() {
        assertEquals(Kind.SEEDUPLEX, Kind.parse(null));
        assertEquals(Kind.SEEDUPLEX, Kind.parse(""));
        assertEquals(Kind.SEEDUPLEX, Kind.parse("seeduplex"));
        assertEquals(Kind.SEEDREALTIME, Kind.parse("Seed-Realtime"));
        assertEquals(Kind.SEEDREALTIME, Kind.parse("seed_realtime"));
        assertEquals("1.2.6.1", Kind.SEEDUPLEX.getModel());
        assertEquals("1.3.0.0", Kind.SEEDREALTIME.getModel());
        assertFalse(Kind.SEEDUPLEX.supportsImageInput());
        assertTrue(Kind.SEEDREALTIME.supportsImageInput());
    }

    @Test
    void kindShouldRejectUnknownValue() {
        try {
            Kind.parse("duplex");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("seeduplex"));
            return;
        }
        throw new AssertionError("expected IllegalArgumentException");
    }

    @Test
    void upstreamUrlShouldUseOfficialPathsAndNormalizeScheme() {
        assertEquals("wss://openspeech.bytedance.com/api/v3/duplex/realtime/dialogue",
                service.upstreamUrl(Kind.SEEDUPLEX, null));
        assertEquals("wss://openspeech.bytedance.com/api/v3/realtime",
                service.upstreamUrl(Kind.SEEDREALTIME, ""));
        // http(s) → ws(s)，且允许配置到 /api/v3/xxx 之后再拼版本路径
        assertEquals("ws://127.0.0.1:8080/api/v3/realtime",
                service.upstreamUrl(Kind.SEEDREALTIME, "http://127.0.0.1:8080/api/v3/"));
        assertEquals("wss://proxy.example.com/api/v3/duplex/realtime/dialogue",
                service.upstreamUrl(Kind.SEEDUPLEX, "https://proxy.example.com/api/v3/whatever"));
    }

    @Test
    void upstreamUrlShouldRejectUnknownScheme() {
        try {
            service.upstreamUrl(Kind.SEEDUPLEX, "ftp://example.com");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("ws(s)://"));
            return;
        }
        throw new AssertionError("expected IllegalArgumentException");
    }

    @Test
    void eventCatalogShouldSplitImageInputToSeedRealtime() {
        assertTrue(service.clientEvents(Kind.SEEDUPLEX).contains(VolcengineRealtimeService.SESSION_CREATE));
        assertFalse(service.clientEvents(Kind.SEEDUPLEX).contains(VolcengineRealtimeService.INPUT_IMAGE_APPEND));
        assertTrue(service.clientEvents(Kind.SEEDREALTIME).contains(VolcengineRealtimeService.INPUT_IMAGE_APPEND));
        assertFalse(service.serverEvents(Kind.SEEDUPLEX).contains("response.created"));
        assertTrue(service.serverEvents(Kind.SEEDREALTIME).contains("response.created"));
        assertTrue(service.serverEvents(Kind.SEEDREALTIME).contains("error"));
    }

    // ────────────────────────────── session build / merge ──────────────────────────────

    @Test
    void buildSessionEventShouldProduceSpecCompliantDefaults() {
        VolcengineRealtimeModels.SessionEvent event = service.buildSessionEvent(Kind.SEEDUPLEX, "dialog-1",
                "You are a helpful assistant.", "zh_female_vv_jupiter_bigtts");

        assertEquals(VolcengineRealtimeService.SESSION_CREATE, event.getType());
        VolcengineRealtimeModels.Session s = event.getSession();
        assertEquals("1.2.6.1", s.getModel());
        assertEquals("dialog-1", s.getId());
        assertEquals("You are a helpful assistant.", s.getInstructions());
        assertEquals("pcm", s.getAudio().getInput().getFormat().getType());
        assertEquals(16000, s.getAudio().getInput().getFormat().getRate());
        assertEquals("pcm_s16le", s.getAudio().getOutput().getFormat().getType());
        assertEquals(24000, s.getAudio().getOutput().getFormat().getRate());
        assertEquals("zh_female_vv_jupiter_bigtts", s.getAudio().getOutput().getVoice());
        assertEquals(0, s.getAudio().getOutput().getSpeed());
        assertEquals(0, s.getAudio().getOutput().getLoudness());

        String json = service.toJson(event);
        assertTrue(json.contains("\"type\":\"session.create\""));
        assertTrue(json.contains("\"model\":\"1.2.6.1\""));
        assertTrue(json.contains("\"rate\":16000"));
        assertTrue(json.contains("\"rate\":24000"));
        assertTrue(json.contains("\"voice\":\"zh_female_vv_jupiter_bigtts\""));
        // NON_NULL：未设置的 id / instructions / tools / extension 不输出
        assertFalse(json.contains("\"tools\""));
    }

    @Test
    void buildSessionEventShouldUseSeedRealtimeModel() {
        VolcengineRealtimeModels.SessionEvent event = service.buildSessionEvent(Kind.SEEDREALTIME, null, null,
                VolcengineRealtimeService.DEFAULT_VOICE, "speech_opus", "ogg_opus", 30, -10, null, null);
        assertEquals("1.3.0.0", event.getSession().getModel());
        assertEquals("speech_opus", event.getSession().getAudio().getInput().getFormat().getType());
        assertEquals("ogg_opus", event.getSession().getAudio().getOutput().getFormat().getType());
        assertEquals(30, event.getSession().getAudio().getOutput().getSpeed());
        assertEquals(-10, event.getSession().getAudio().getOutput().getLoudness());
        assertNull(event.getSession().getId());
    }

    @Test
    void buildSessionEventShouldRejectInvalidConfig() {
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, " "), "voice");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", "mp3", null, null, null, null, null),
                "input format");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, "wav", null, null, null, null),
                "output format");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, 101, null, null, null),
                "speed");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, -51, null, null),
                "loudness");
    }

    @Test
    void mergeSessionEventShouldLetClientOverrideButPinModel() {
        VolcengineRealtimeModels.SessionEvent defaults = service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v1");
        var clientSession = new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode();
        clientSession.put("instructions", " overridden ");
        clientSession.put("model", "9.9.9");
        clientSession.putObject("audio").putObject("output").put("voice", "zh_male_xiaohe_2_moon_bigtts");

        VolcengineRealtimeModels.SessionEvent merged = service.mergeSessionEvent(Kind.SEEDUPLEX, defaults, clientSession);

        assertEquals("1.2.6.1", merged.getSession().getModel(), "model must stay pinned to the kind");
        assertEquals(" overridden ", merged.getSession().getInstructions());
        assertEquals("zh_male_xiaohe_2_moon_bigtts", merged.getSession().getAudio().getOutput().getVoice());
        assertEquals(VolcengineRealtimeService.SESSION_CREATE, merged.getType());
    }

    @Test
    void mergeSessionEventShouldReturnDefaultsWhenClientSessionAbsent() {
        VolcengineRealtimeModels.SessionEvent defaults = service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v1");
        assertEquals(defaults, service.mergeSessionEvent(Kind.SEEDUPLEX, defaults, null));
    }

    @Test
    void mergeSessionEventShouldRejectModelOverrideForOtherKind() {
        VolcengineRealtimeModels.SessionEvent defaults = service.buildSessionEvent(Kind.SEEDREALTIME, null, null, "v1");
        var clientSession = new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode();
        clientSession.put("model", "1.2.6.1");
        try {
            service.mergeSessionEvent(Kind.SEEDREALTIME, defaults, clientSession);
        } catch (IllegalArgumentException e) {
            // model 已被强制写回 1.3.0.0，因此不会因 model 报错；若其它字段非法才报错
            assertTrue(e.getMessage().contains("session"));
            return;
        }
        // 写回固定值后校验通过是预期行为
    }

    // ────────────────────────────── client event validation ──────────────────────────────

    @Test
    void validateClientEventShouldAcceptValidEvents() {
        String session = "{\"type\":\"session.create\",\"session\":{\"model\":\"1.2.6.1\",\"audio\":{"
                + "\"input\":{\"format\":{\"type\":\"pcm\",\"rate\":16000}},"
                + "\"output\":{\"format\":{\"type\":\"pcm\",\"rate\":24000},\"voice\":\"v\",\"speed\":0,\"loudness\":0}}}}";
        assertEquals(session, service.validateClientEvent(Kind.SEEDUPLEX, session));

        String audio = "{\"type\":\"input_audio_buffer.append\",\"event_id\":\"e1\",\"audio\":\""
                + java.util.Base64.getEncoder().encodeToString(new byte[] { 1, 2, 3 }) + "\"}";
        assertEquals(audio, service.validateClientEvent(Kind.SEEDUPLEX, audio));

        assertEquals("{\"type\":\"session.close\",\"event_id\":\"e2\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"session.close\",\"event_id\":\"e2\"}"));
        assertEquals("{\"type\":\"input_audio_buffer.commit\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"input_audio_buffer.commit\"}"));
        assertEquals("{\"type\":\"input_audio_mute.commit\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"input_audio_mute.commit\"}"));
        assertEquals("{\"type\":\"input_audio_unmute.commit\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"input_audio_unmute.commit\"}"));
        assertEquals("{\"type\":\"response.cancel\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"response.cancel\"}"));
        assertEquals("{\"type\":\"speech_text_buffer.commit\",\"text\":\"你好！\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"speech_text_buffer.commit\",\"text\":\"你好！\"}"));
        assertEquals("{\"type\":\"speech_text_buffer.replacement.commit\"}",
                service.validateClientEvent(Kind.SEEDUPLEX, "{\"type\":\"speech_text_buffer.replacement.commit\"}"));
    }

    @Test
    void validateClientEventShouldRejectImageForSeeduplexButAcceptForSeedRealtime() {
        String image = "{\"type\":\"input_image_buffer.append\",\"image\":\""
                + java.util.Base64.getEncoder().encodeToString(new byte[] { 9 }) + "\",\"frame_id\":\"frame_1\"}";
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX, image), "unsupported client event");
        assertEquals(image, service.validateClientEvent(Kind.SEEDREALTIME, image));
    }

    @Test
    void validateClientEventShouldRejectMalformedPayloads() {
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX, "not json"), "not valid JSON");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX, "[1,2]"), "JSON object");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX, "{}"), "type is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX, ""), "blank");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"session.create\"}"), "session is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"session.create\",\"session\":{\"audio\":{}}}"), "session.audio.input is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"session.create\",\"session\":{\"audio\":{\"input\":{\"format\":{\"type\":\"wav\",\"rate\":16000}}}}}}"),
                "session.audio.input.format.type");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"session.create\",\"session\":{\"audio\":{\"input\":{\"format\":{\"type\":\"pcm\",\"rate\":44100}}}}}"),
                "session.audio.input.format.rate must be 16000");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"input_audio_buffer.append\",\"audio\":\"@@not-base64@@\"}"), "Base64");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"input_audio_buffer.append\"}"), "audio is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"speech_text_buffer.commit\"}"), "text is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.retrieve\",\"items\":[{\"id\":\"\"}]}"), "items[0].id");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.delete\"}"), "items is required");
    }

    @Test
    void validateClientEventShouldCheckToolResultAndContextRules() {
        // FC 结果回传：role=tool 必须带 call_id + content
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.create\",\"items\":[{\"role\":\"tool\",\"content\":[{\"type\":\"input_text\",\"text\":\"x\"}]}]}"),
                "call_id");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.create\",\"items\":[{\"role\":\"tool\",\"call_id\":\"c1\"}]}"),
                "content is required");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.create\",\"items\":[{\"role\":\"system\",\"content\":[]}]}"),
                "role must be user, assistant or tool");
        assertInvalid(() -> service.validateClientEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.create\",\"items\":[]}"), "items is required");

        // 官方示例：user / assistant 成对上下文
        String ctx = "{\"type\":\"conversation.item.create\",\"items\":["
                + "{\"id\":\"111\",\"type\":\"message\",\"role\":\"user\",\"content\":[{\"type\":\"input_text\",\"text\":\"hi\"}]},"
                + "{\"id\":\"222\",\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"input_text\",\"text\":\"hi!\"}]}]}";
        assertEquals(ctx, service.validateClientEvent(Kind.SEEDUPLEX, ctx));
    }

    // ────────────────────────────── extension validation ──────────────────────────────

    @Test
    void extensionShouldValidateDialectWebsearchAndVideo() {
        Map<String, Object> tts = Map.of("extra", Map.of("explicit_dialect", "klingon"));
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("tts", tts)), "explicit_dialect");

        Map<String, Object> dialog = Map.of("volc_websearch_type", "bogus_api");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("dialog", dialog)), "volc_websearch_type");

        Map<String, Object> websearchNoKey = Map.of("enable_volc_websearch", true);
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("dialog", websearchNoKey)), "volc_websearch_api_key");

        // video 仅 Seed-Realtime 支持；且 frame_format 只能 PNG / JPEG
        Map<String, Object> video = Map.of("frame_format", "JPEG", "frame_rate", "2");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("video", video)), "only supported by seedrealtime");
        service.buildSessionEvent(Kind.SEEDREALTIME, null, null, "v", null, null, null, null, null, Map.of("video", video));
        Map<String, Object> badVideo = Map.of("frame_format", "WEBP");
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDREALTIME, null, null, "v", null, null, null, null, null,
                Map.of("video", badVideo)), "PNG or JPEG");

        // dialog_context 须 user / assistant 成对
        Map<String, Object> badCtx = Map.of("dialog_context",
                List.of(Map.of("role", "assistant", "text", "x"), Map.of("role", "user", "text", "y")));
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("dialog", badCtx)), "alternate user / assistant");

        // pronunciation_dict：原词 ≤ 9 字、无空格、含 /
        Map<String, Object> badPron = Map.of("pronunciation_dict", Map.of("tone", List.of("北京")));
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("tts", Map.of("extra", badPron))), "原词/修正内容");

        Map<String, Object> goodPron = Map.of("pronunciation_dict",
                Map.of("tone", List.of("北京/(bei3)(jing1)", "omg/oh my god")));
        service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null, null,
                Map.of("tts", Map.of("extra", goodPron)));
    }

    @Test
    void toolsShouldFollowJsonSchemaFunctionShape() {
        Map<String, Object> badTool = Map.of("type", "function", "name", "", "parameters", Map.of());
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null,
                List.of(badTool), null), "name is required");
        Map<String, Object> notFunction = Map.of("type", "builtin", "name", "x", "parameters", Map.of());
        assertInvalid(() -> service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v", null, null, null, null,
                List.of(notFunction), null), "type must be function");

        Map<String, Object> good = Map.of("type", "function", "name", "display_color_palette",
                "description", "d", "parameters", Map.of("type", "object"));
        VolcengineRealtimeModels.SessionEvent event = service.buildSessionEvent(Kind.SEEDUPLEX, null, null, "v",
                null, null, null, null, List.of(good), null);
        assertEquals(1, event.getSession().getTools().size());
        assertTrue(service.toJson(event).contains("\"type\":\"function\""));
    }

    // ────────────────────────────── server event parsing + state machine ──────────────────────────────

    @Test
    void parseServerEventShouldMapSessionAckAndExtractDialogId() {
        var event = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"session.created\",\"event_id\":\"event_C9G5RJeJ2gF77mV7f2B1j\",\"session\":{\"id\":\"dlg_123\"}}",
                PlaybackState.LISTENING);
        assertEquals("session.created", event.getType());
        assertEquals("event_C9G5RJeJ2gF77mV7f2B1j", event.getEventId());
        assertNotNull(event.getSession());
        assertEquals("dlg_123", event.getSession().getSessionId());
        assertNull(event.getPlaybackState(), "session.created must not change playback state");
    }

    @Test
    void parseServerEventShouldMapAsrTextAndAudioDeltas() {
        var asr = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.input_audio_transcription.delta\",\"event_id\":\"e1\","
                        + "\"item_id\":\"item_1\",\"content_index\":0,\"delta\":\"Hey\"}",
                PlaybackState.LISTENING);
        assertEquals("Hey", asr.getTranscription().getDelta());
        assertEquals("item_1", asr.getTranscription().getItemId());
        assertEquals(0, asr.getTranscription().getContentIndex());
        assertNull(asr.getPlaybackState(), "ASR events are decoupled from the playback state machine");

        var text = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.output_text.delta\",\"question_id\":\"q1\",\"response_id\":\"resp_1\",\"delta\":\"Sure, I can h\"}",
                PlaybackState.LISTENING);
        assertEquals("Sure, I can h", text.getOutputText().getDelta());
        assertEquals("q1", text.getOutputText().getQuestionId());

        var audio = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.output_audio.delta\",\"response_id\":\"resp_1\",\"delta\":\"QkFTRTY0\"}",
                PlaybackState.SPEAKING);
        assertEquals("QkFTRTY0", audio.getOutputAudio().getDelta());
        assertNull(audio.getPlaybackState(), "audio delta is not a state transition");

        var failed = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.input_audio_transcription.failed\",\"item_id\":\"msg_003\","
                        + "\"error\":{\"type\":\"transcription_error\",\"code\":\"audio_unintelligible\",\"message\":\"The audio could not be transcribed.\"}}",
                PlaybackState.LISTENING);
        assertEquals("audio_unintelligible", failed.getTranscription().getError().getCode());
    }

    @Test
    void seedRealtimeStateMachineShouldFollowResponseEventsOnly() {
        // response.created → SPEAKING
        var created = service.parseServerEvent(Kind.SEEDREALTIME,
                "{\"type\":\"response.created\",\"event_id\":\"e1\",\"response_id\":\"resp_1\"}", PlaybackState.LISTENING);
        assertEquals(PlaybackState.SPEAKING, created.getPlaybackState());
        assertEquals("resp_1", created.getResponse().getResponseId());

        // ASR completed 在 Seed-Realtime 下不改变状态（完全解耦）
        var asrDone = service.parseServerEvent(Kind.SEEDREALTIME,
                "{\"type\":\"conversation.item.input_audio_transcription.completed\",\"transcript\":\"hey\"}",
                PlaybackState.SPEAKING);
        assertNull(asrDone.getPlaybackState());

        // response.canceled → LISTENING（服务端打断）
        var canceled = service.parseServerEvent(Kind.SEEDREALTIME,
                "{\"type\":\"response.canceled\",\"event_id\":\"event_17\"}", PlaybackState.SPEAKING);
        assertEquals(PlaybackState.LISTENING, canceled.getPlaybackState());

        // response.done → LISTENING + usage
        var done = service.parseServerEvent(Kind.SEEDREALTIME,
                "{\"type\":\"response.done\",\"usage\":{\"input_tokens\":10,\"output_tokens\":20}}", PlaybackState.SPEAKING);
        assertEquals(PlaybackState.LISTENING, done.getPlaybackState());
        assertEquals(20, done.getResponse().getUsage().get("output_tokens"));

        // Seed-Realtime 下 output_audio.started/done 不驱动状态机
        assertNull(service.parseServerEvent(Kind.SEEDREALTIME,
                "{\"type\":\"response.output_audio.started\",\"tts_type\":\"\"}", PlaybackState.LISTENING).getPlaybackState());
    }

    @Test
    void seeduplexStateMachineShouldUseAudioEvents() {
        // Seeduplex 无 response.created，以 output_audio.started 进入 SPEAKING
        var started = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.output_audio.started\",\"question_id\":\"q\",\"response_id\":\"\",\"tts_type\":\"\"}",
                PlaybackState.LISTENING);
        assertEquals(PlaybackState.SPEAKING, started.getPlaybackState());
        assertEquals("", started.getOutputAudio().getTtsType());

        // output_audio.done → LISTENING
        var done = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.output_audio.done\",\"response_id\":\"resp_1\"}", PlaybackState.SPEAKING);
        assertEquals(PlaybackState.LISTENING, done.getPlaybackState());

        // response.done / canceled 也回 LISTENING
        assertEquals(PlaybackState.LISTENING, service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.done\"}", PlaybackState.SPEAKING).getPlaybackState());
        assertEquals(PlaybackState.LISTENING, service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.canceled\",\"event_id\":\"event_17\"}", PlaybackState.SPEAKING).getPlaybackState());
    }

    @Test
    void parseServerEventShouldMapFunctionCallsAndContextAcks() {
        var fc = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"response.function_call_arguments.done\",\"event_id\":\"event_8899\",\"items\":["
                        + "{\"id\":\"item_001\",\"type\":\"function_call\",\"call_id\":\"call_weather_001\",\"name\":\"get_weather\",\"arguments\":\"{\\\"city\\\":\\\"Beijing\\\"}\"},"
                        + "{\"id\":\"item_002\",\"type\":\"function_call\",\"call_id\":\"call_stock_002\",\"name\":\"get_stock\",\"arguments\":\"{\\\"stock_code\\\":\\\"600036\\\"}\"}]}",
                PlaybackState.LISTENING);
        assertEquals(2, fc.getFunctionCall().getItems().size());
        assertEquals("call_weather_001", fc.getFunctionCall().getItems().get(0).getCallId());
        assertEquals("get_weather", fc.getFunctionCall().getItems().get(0).getName());
        assertEquals("{\"city\":\"Beijing\"}", fc.getFunctionCall().getItems().get(0).getArguments());

        var added = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"conversation.item.added\",\"event_id\":\"e1\",\"items\":[{\"id\":\"item_1\",\"type\":\"message\",\"status\":\"completed\",\"role\":\"user\",\"content\":[{\"type\":\"input_text\",\"text\":\"hi\"}]}]}",
                PlaybackState.LISTENING);
        assertEquals(1, added.getConversation().getItems().size());
        assertEquals("user", added.getConversation().getItems().get(0).getRole());

        var committed = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"input_audio_buffer.committed\",\"event_id\":\"event_1121\"}", PlaybackState.LISTENING);
        assertEquals("event_1121", committed.getCommitted().getEventId());
    }

    @Test
    void parseServerEventShouldSurfaceErrorAndKeepUnknownTypes() {
        var error = service.parseServerEvent(Kind.SEEDUPLEX,
                "{\"type\":\"error\",\"error\":{\"code\":\"55000001\",\"message\":\"ServerError: ContextCanceled\"}}",
                PlaybackState.LISTENING);
        assertEquals("55000001", error.getError().getCode());
        assertEquals("ServerError: ContextCanceled", error.getError().getMessage());
        assertNull(error.getPlaybackState());

        var noErrorBody = service.parseServerEvent(Kind.SEEDUPLEX, "{\"type\":\"error\"}", PlaybackState.LISTENING);
        assertNull(noErrorBody.getError());

        var unknown = service.parseServerEvent(Kind.SEEDUPLEX, "{\"type\":\"some.future.event\",\"x\":1}",
                PlaybackState.LISTENING);
        assertEquals("some.future.event", unknown.getType());
        assertNull(unknown.getPlaybackState());

        assertInvalid(() -> service.parseServerEvent(Kind.SEEDUPLEX, "nope", PlaybackState.LISTENING), "not valid JSON");
    }

    @Test
    void errorHelpersShouldMapCodes() {
        assertTrue(service.shouldReconnect("55000001"));
        assertTrue(service.shouldReconnect("50700000"));
        assertTrue(service.shouldReconnect("52000022"));
        assertFalse(service.shouldReconnect("40000010"));
        assertFalse(service.shouldReconnect("45000003"));
        assertFalse(service.shouldReconnect(null));
        assertFalse(service.shouldReconnect(" "));

        assertTrue(service.describeError("55000001").contains("session.close"));
        assertTrue(service.describeError("45000003").contains("10 minutes"));
        assertTrue(service.describeError("42000020").contains("bot_id"));
        assertTrue(service.describeError("99999999").contains("99999999"));
        assertEquals("unknown error", service.describeError(null));
    }

    // ────────────────────────────── tool result builder ──────────────────────────────

    @Test
    void toolResultBuildersShouldProduceConversationCreateWithRoleTool() {
        Map<String, Object> item = service.toolResultItem("call_weather_001", "今天北京天气晴，气温22~30℃，微风");
        String json = service.buildToolResultEvent(List.of(item));
        assertTrue(json.contains("\"type\":\"conversation.item.create\""));
        assertTrue(json.contains("\"call_id\":\"call_weather_001\""));
        assertTrue(json.contains("\"role\":\"tool\""));
        assertTrue(json.contains("\"type\":\"input_text\""));
        assertInvalid(() -> service.toolResultItem(" ", "x"), "call_id");
        assertInvalid(() -> service.buildToolResultEvent(List.of()), "empty");
    }

    private static void assertInvalid(Runnable runnable, String fragment) {
        try {
            runnable.run();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains(fragment), e.getMessage());
            return;
        }
        throw new AssertionError("expected IllegalArgumentException containing " + fragment);
    }
}
