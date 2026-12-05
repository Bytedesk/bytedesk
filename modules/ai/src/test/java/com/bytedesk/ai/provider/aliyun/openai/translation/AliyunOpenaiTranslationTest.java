/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.translation;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationOptions;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E8 / E10：OpenAI 兼容文本翻译（同步 + [DONE] SSE）、LiveTranslate 请求体与校验。
 */
class AliyunOpenaiTranslationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), "",
                server.url("/compatible-mode/v1").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void translatePutsTranslationOptionsAtTopLevelAndParsesOpenAiResponse() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"id":"chatcmpl-1","object":"chat.completion","model":"qwen-mt-flash",
                         "choices":[{"index":0,"finish_reason":"stop","message":{"role":"assistant","content":"Hello"}}],
                         "usage":{"prompt_tokens":5,"completion_tokens":2,"total_tokens":7},
                         "request_id":"req-1"}
                        """).build());
        AliyunOpenaiTranslationRequest request = textRequest(false);

        DashscopeTranslationResponse response = new AliyunOpenaiTranslationService(support).translate(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-mode/v1/chat/completions", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals(1, body.path("messages").size());
        assertEquals("user", body.path("messages").get(0).path("role").asText());
        // HTTP shape: translation_options is a top-level parameter, not nested under extra_body / parameters
        assertEquals("English", body.path("translation_options").path("target_lang").asText());
        assertTrue(body.path("translation_options").path("terms").get(0).path("source").asText().equals("视频"));
        assertTrue(body.path("stream").isMissingNode());

        assertEquals("Hello", response.getContent());
        assertEquals("stop", response.getFinishReason());
        assertEquals(7, response.getUsage().get("total_tokens"));
        assertEquals("req-1", response.getRequestId());
    }

    @Test
    void translateStreamStopsAtDoneSentinel() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("""
                        data:{"id":"c1","object":"chat.completion.chunk","choices":[{"index":0,"delta":{"role":"assistant","content":""}}]}

                        data:{"id":"c1","object":"chat.completion.chunk","choices":[{"index":0,"delta":{"content":"Hel"}}]}

                        data:{"id":"c1","object":"chat.completion.chunk","choices":[{"index":0,"delta":{"content":"lo"},"finish_reason":"stop"}],"usage":{"total_tokens":7}}

                        data: [DONE]

                        """)
                .build());
        AliyunOpenaiTranslationRequest request = textRequest(true);
        List<String> events = new CopyOnWriteArrayList<>();

        AliyunSseSupport.StreamHandle handle = new AliyunOpenaiTranslationService(support).translateStream(request, events::add);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.isCompletedNormally());

        RecordedRequest recorded = server.takeRequest();
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertTrue(body.path("stream").asBoolean());
        // three chunks + the [DONE] sentinel are forwarded; stream terminates at [DONE]
        assertEquals(4, events.size(), () -> "expected 4 forwarded events but got " + events);
        assertEquals("[DONE]", events.get(3));
        assertTrue(events.get(1).contains("Hel"));
        handle.close();
    }

    @Test
    void translateStreamSurfacesUpstreamRejectionBeforeFirstByte() {
        server.enqueue(new MockResponse.Builder().code(401).addHeader("Content-Type", "application/json")
                .body("""
                        {"error":{"code":"InvalidApiKey","message":"invalid api key","request_id":"req-e"}}
                        """).build());
        AliyunOpenaiTranslationRequest request = textRequest(true);

        AliyunSseSupport.StreamHandle handle = new AliyunOpenaiTranslationService(support).translateStream(request);
        assertFalse(AliyunSseSupport.awaitConnected(handle));
        assertTrue(handle.upstreamError() instanceof AliyunSseSupport.UpstreamStatusException);
        assertEquals(401, ((AliyunSseSupport.UpstreamStatusException) handle.upstreamError()).status().value());
        handle.close();
    }

    // ────────────────────────────── E10 LiveTranslate ──────────────────────────────

    @Test
    void liveTranslateBuildsContentArrayWithAudioAndForwardsAudioChunks() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("""
                        data:{"id":"c1","object":"chat.completion.chunk","choices":[{"index":0,"delta":{"content":"Hel"}}]}

                        data:{"id":"c1","object":"chat.completion.chunk","choices":[{"index":0,"delta":{"audio":{"data":"QUJD","id":"a1","expires_at":1764755500}}}]}

                        data: [DONE]

                        """).build());
        AliyunOpenaiLiveTranslateRequest request = audioRequest();
        request.setModalities(List.of("text", "audio"));
        request.setOutputAudio(new AliyunOpenaiLiveTranslateRequest.AudioOutput());
        request.getOutputAudio().setVoice("Cherry");
        request.getOutputAudio().setFormat("wav");
        request.setIncludeUsage(true);
        List<String> events = new CopyOnWriteArrayList<>();

        AliyunSseSupport.StreamHandle handle = new AliyunOpenaiLiveTranslateService(support).translate(request, events::add);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)));

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-mode/v1/chat/completions", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertTrue(body.path("stream").asBoolean(), "stream=true is mandatory");
        JsonNode content = body.path("messages").get(0).path("content");
        assertEquals(1, content.size());
        assertEquals("input_audio", content.get(0).path("type").asText());
        assertEquals("wav", content.get(0).path("input_audio").path("format").asText());
        assertEquals("English", body.path("translation_options").path("target_lang").asText());
        assertEquals("audio", body.path("modalities").get(1).asText());
        assertEquals("Cherry", body.path("audio").path("voice").asText());
        assertEquals("wav", body.path("audio").path("format").asText());
        assertTrue(body.path("stream_options").path("include_usage").asBoolean());

        // audio chunk is passed through untouched (not dropped / not aggregated)
        assertEquals(3, events.size());
        assertTrue(events.get(1).contains("\"audio\":{\"data\":\"QUJD\""));
        assertEquals("[DONE]", events.get(2));
        handle.close();
    }

    @Test
    void liveTranslateBuildsVideoContentAndDefaultsAudioFormatToWav() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("data: [DONE]\n\n").build());
        AliyunOpenaiLiveTranslateRequest request = new AliyunOpenaiLiveTranslateRequest();
        request.setModel("qwen3-livetranslate-flash");
        request.setInputVideo("https://v.example.com/clip.mp4");
        request.setTranslationOptions(options());
        request.setOutputAudio(new AliyunOpenaiLiveTranslateRequest.AudioOutput());
        request.getOutputAudio().setVoice("Cherry");
        request.setSpeechRate(1.2);

        AliyunSseSupport.StreamHandle handle = new AliyunOpenaiLiveTranslateService(support).translate(request);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)));
        JsonNode body = MAPPER.readTree(server.takeRequest().getBody().utf8());
        JsonNode content = body.path("messages").get(0).path("content");
        assertEquals("video_url", content.get(0).path("type").asText());
        assertEquals("https://v.example.com/clip.mp4", content.get(0).path("video_url").path("url").asText());
        assertEquals("wav", body.path("audio").path("format").asText());
        assertEquals(1.2, body.path("speech_rate").asDouble());
        assertNull(body.get("modalities"));
        handle.close();
    }

    @Test
    void liveTranslateValidationRejectsAmbiguousInputAndMissingOptions() {
        AliyunOpenaiLiveTranslateService service = new AliyunOpenaiLiveTranslateService(support);

        AliyunOpenaiLiveTranslateRequest both = audioRequest();
        both.setInputVideo("https://v/x.mp4");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.translate(both)).getKind());

        AliyunOpenaiLiveTranslateRequest neither = audioRequest();
        neither.setInputAudio(null);
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.translate(neither)).getKind());

        AliyunOpenaiLiveTranslateRequest noTarget = audioRequest();
        noTarget.getTranslationOptions().setTargetLang(null);
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.translate(noTarget)).getKind());

        AliyunOpenaiLiveTranslateRequest audioWithoutVoice = audioRequest();
        audioWithoutVoice.setModalities(List.of("audio"));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.translate(audioWithoutVoice)).getKind());

        AliyunOpenaiLiveTranslateRequest badFormat = audioRequest();
        badFormat.setModalities(List.of("audio"));
        badFormat.setOutputAudio(new AliyunOpenaiLiveTranslateRequest.AudioOutput());
        badFormat.getOutputAudio().setVoice("Cherry");
        badFormat.getOutputAudio().setFormat("mp3");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.translate(badFormat)).getKind());

        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── fixtures ──────────────────────────────

    private static AliyunOpenaiTranslationRequest textRequest(boolean stream) {
        AliyunOpenaiTranslationRequest request = new AliyunOpenaiTranslationRequest();
        request.setModel("qwen-mt-flash");
        request.setText("你好");
        request.setStream(stream);
        request.setTranslationOptions(options());
        request.getTranslationOptions().setTerms(List.of(java.util.Map.of("source", "视频", "target", "video")));
        return request;
    }

    private static AliyunOpenaiLiveTranslateRequest audioRequest() {
        AliyunOpenaiLiveTranslateRequest request = new AliyunOpenaiLiveTranslateRequest();
        request.setModel("qwen3-livetranslate-flash");
        AliyunOpenaiLiveTranslateRequest.AudioInput audio = new AliyunOpenaiLiveTranslateRequest.AudioInput();
        audio.setData("https://a.example.com/cherry.wav");
        audio.setFormat("wav");
        request.setInputAudio(audio);
        request.setTranslationOptions(options());
        return request;
    }

    private static DashscopeTranslationOptions options() {
        DashscopeTranslationOptions options = new DashscopeTranslationOptions();
        options.setSourceLang("Chinese");
        options.setTargetLang("English");
        return options;
    }
}
