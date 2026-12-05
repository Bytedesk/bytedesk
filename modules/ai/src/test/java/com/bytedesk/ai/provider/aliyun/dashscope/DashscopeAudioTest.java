/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:55:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrFiletransRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrFiletransService;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrService;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAudioTaskOwnership;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAudioTaskResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeCaptionerRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeCaptionerService;
import com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeAudioGenerationRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeAudioGenerationService;
import com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeTtsRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeTtsResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeTtsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * P2 非实时音视频：请求体形态、SSE 透传、任务归属、参数校验。
 */
class DashscopeAudioTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false),
                server.url("/api/v1").toString(), "");
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    // ────────────────────────────── N1 ASR ──────────────────────────────

    @Test
    void asrBuildsMessagesWithContextAndMandatoryParameters() throws Exception {
        server.enqueue(json("""
                {"output":{"sentence":{"sentence_id":1,"begin_time":120,"end_time":6228,"text":"你好","sentence_end":true,
                 "words":[]},"text":"你好"},"usage":{"duration":6,"total_tokens":94},"request_id":"req-asr"}
                """));
        DashscopeAsrRequest request = new DashscopeAsrRequest();
        request.setModel("qwen-audio-3.1-asr-flash");
        request.setAudio(new DashscopeAsrRequest.AudioInput("https://a.example.com/x.wav", null, "wav", 16000));
        request.setContext(List.of(
                new DashscopeAsrRequest.ContextMessage("user", "玄枢"),
                new DashscopeAsrRequest.ContextMessage("assistant", "好的")));
        request.setLanguageHints(List.of("zh"));

        DashscopeAsrResponse response = new DashscopeAsrService(support).recognize(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/aigc/multimodal-generation/generation", recorded.getUrl().encodedPath());
        assertEquals("disable", recorded.getHeaders().get("X-DashScope-SSE"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        JsonNode messages = body.path("messages");
        assertEquals(3, messages.size());
        assertEquals("input_text", messages.get(0).path("content").get(0).path("type").asText());
        assertEquals("text", messages.get(1).path("content").get(0).path("type").asText());
        assertEquals("input_audio", messages.get(2).path("content").get(0).path("type").asText());
        assertEquals("https://a.example.com/x.wav", messages.get(2).path("content").get(0).path("input_audio").path("data").asText());
        assertEquals("wav", body.path("parameters").path("format").asText());
        assertEquals("16000", body.path("parameters").path("sample_rate").asText());

        assertEquals("你好", response.getText());
        assertEquals("req-asr", response.getRequestId());
        assertEquals(94, response.getUsage().get("total_tokens"));
        assertNotNull(response.getSentence());
    }

    @Test
    void asrStreamForwardsSentenceEventsAndSetsSseHeader() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("""
                        id:1
                        event:result-generated
                        data:{"output":{"sentence":{"sentence_id":1,"text":"你","sentence_end":false}}}

                        id:2
                        event:result-generated
                        data:{"output":{"sentence":{"sentence_id":1,"text":"你好","sentence_end":true},"text":"你好"},"usage":{"duration":6}}

                        """).build());
        DashscopeAsrRequest request = new DashscopeAsrRequest();
        request.setModel("qwen-audio-3.1-asr-flash");
        request.setAudio(new DashscopeAsrRequest.AudioInput(null, "data:audio/wav;base64,QUJD", "wav", null));
        request.setStream(true);
        List<String> events = new CopyOnWriteArrayList<>();

        AliyunSseSupport.StreamHandle handle = new DashscopeAsrService(support).recognizeStream(request, events::add);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.isCompletedNormally());

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-SSE"));
        assertEquals(2, events.size());
        assertTrue(events.get(1).contains("\"sentence_end\":true"));
        handle.close();
    }

    @Test
    void asrValidationRejectsMissingFormatAndAmbiguousAudio() {
        DashscopeAsrService service = new DashscopeAsrService(support);

        DashscopeAsrRequest noFormat = new DashscopeAsrRequest();
        noFormat.setModel("m");
        noFormat.setAudio(new DashscopeAsrRequest.AudioInput("https://a/x.wav", null, null, null));
        assertKind(() -> service.recognize(noFormat));

        DashscopeAsrRequest both = new DashscopeAsrRequest();
        both.setModel("m");
        both.setAudio(new DashscopeAsrRequest.AudioInput("https://a/x.wav", "data:audio/wav;base64,QUJD", "wav", null));
        assertKind(() -> service.recognize(both));

        DashscopeAsrRequest tooManyHints = new DashscopeAsrRequest();
        tooManyHints.setModel("m");
        tooManyHints.setAudio(new DashscopeAsrRequest.AudioInput("https://a/x.wav", null, "wav", null));
        tooManyHints.setLanguageHints(List.of("zh", "en", "ja", "ko", "vi"));
        assertKind(() -> service.recognize(tooManyHints));

        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── N2 Filetrans ──────────────────────────────

    @Test
    void filetransSubmitsWithAsyncHeaderAndEmptyParametersObject() throws Exception {
        server.enqueue(json("""
                {"output":{"task_id":"task-1","task_status":"PENDING"},"request_id":"req-f"}
                """));
        DashscopeAsrFiletransRequest request = new DashscopeAsrFiletransRequest();
        request.setModel("qwen-audio-3.1-asr-flash-filetrans");
        request.setFileUrls(List.of("https://a.example.com/long.wav"));

        DashscopeAudioTaskResponse response = newFiletransService().submit(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/audio/asr/transcription", recorded.getUrl().encodedPath());
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-Async"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("https://a.example.com/long.wav", body.path("input").path("file_urls").get(0).asText());
        assertTrue(body.path("parameters").isObject(), "parameters must be present even when empty");
        assertEquals(0, body.path("parameters").size());

        assertEquals("task-1", response.getTaskId());
        assertEquals("PENDING", response.getTaskStatus());
    }

    @Test
    void filetransQueryExposesSubtaskFailuresAndEnforcesOwnership() throws Exception {
        server.enqueue(json("""
                {"output":{"task_id":"task-1","task_status":"PENDING"},"request_id":"req-s"}
                """));
        server.enqueue(json("""
                {"output":{"task_id":"task-1","task_status":"SUCCEEDED","submit_time":"t1","scheduled_time":"t2","end_time":"t3",
                 "results":[{"file_url":"https://a/x.wav","subtask_status":"FAILED","code":"Err","message":"bad"}]},
                 "usage":{"duration":6},"request_id":"req-q"}
                """));
        DashscopeAsrFiletransService service = newFiletransService();
        service.submit(filetransRequest());
        server.takeRequest();

        DashscopeAudioTaskResponse task = service.get("task-1", null);

        assertEquals("SUCCEEDED", task.getTaskStatus());
        assertEquals(1, task.getResults().size());
        assertEquals("FAILED", task.getResults().get(0).get("subtask_status"));
        assertFalse(task.isAllSubtasksSucceeded(), "a failed subtask must not be reported as success");

        // a user from another organization must not read the task
        AliyunRestClientSupport otherOrg = support(providers(), authServiceFor(user("org-b", false), false),
                server.url("/api/v1").toString(), "");
        DashscopeAudioTaskOwnership otherOwnership = new DashscopeAudioTaskOwnership(otherOrg);
        DashscopeAsrFiletransService otherService = new DashscopeAsrFiletransService(otherOrg, otherOwnership);
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> otherService.get("task-1", null)).getKind());
    }

    @Test
    void filetransQueryWithoutLedgerEntryRequiresAdmin() {
        AliyunRestClientSupport nonAdmin = support(providers(), authServiceFor(user("org-a", false), false),
                server.url("/api/v1").toString(), "");
        DashscopeAsrFiletransService service = new DashscopeAsrFiletransService(nonAdmin,
                new DashscopeAudioTaskOwnership(nonAdmin));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> service.get("unknown-task", null)).getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void filetransValidationRejectsMultipleUrlsAndBadSpeakerCount() {
        DashscopeAsrFiletransService service = newFiletransService();

        DashscopeAsrFiletransRequest two = filetransRequest();
        two.setFileUrls(List.of("https://a/1.wav", "https://a/2.wav"));
        assertKind(() -> service.submit(two));

        DashscopeAsrFiletransRequest badCount = filetransRequest();
        badCount.setSpeakerCount(1);
        assertKind(() -> service.submit(badCount));
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── N5 Captioner ──────────────────────────────

    @Test
    void captionerUsesSingularFileUrlAndSharesTaskQuery() throws Exception {
        server.enqueue(json("""
                {"output":{"task_id":"cap-1","task_status":"PENDING"},"request_id":"req-c"}
                """));
        server.enqueue(json("""
                {"request_id":"req-cq","output":{"task_id":"cap-1","task_status":"SUCCEEDED","file_url":"https://a/x.wav",
                 "subtask_status":"SUCCEEDED","transcription_url":"https://r.example.com/annotation.json"}}
                """));
        DashscopeCaptionerRequest request = new DashscopeCaptionerRequest();
        request.setModel("qwen-audio-3.1-captioner");
        request.setFileUrl("https://a.example.com/meeting.wav");
        request.setChannelId(List.of(0));
        request.setAudioSeparationEnabled(true);
        request.setAudioSeparationMaxSpk(3);

        DashscopeCaptionerService service = newCaptionerService();
        service.submit(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-Async"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("https://a.example.com/meeting.wav", body.path("input").path("file_url").asText());
        assertTrue(body.path("input").get("file_urls") == null, "captioner must not send file_urls");
        assertEquals(3, body.path("parameters").path("audio_separation_max_spk").asInt());

        DashscopeAudioTaskResponse task = service.get("cap-1", null);
        assertEquals("SUCCEEDED", task.getTaskStatus());
        assertEquals("https://r.example.com/annotation.json", task.getTranscriptionUrl());
        assertTrue(task.isAllSubtasksSucceeded());
    }

    @Test
    void captionerValidationRejectsMaxSpkWithoutSeparation() {
        DashscopeCaptionerRequest request = new DashscopeCaptionerRequest();
        request.setModel("qwen-audio-3.1-captioner");
        request.setFileUrl("https://a/x.wav");
        request.setAudioSeparationEnabled(false);
        request.setAudioSeparationMaxSpk(3);
        assertKind(() -> newCaptionerService().submit(request));
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── N3 / N4 TTS ──────────────────────────────

    @Test
    void ttsPutsParametersInsideInputAndParsesAudioUrl() throws Exception {
        server.enqueue(json("""
                {"output":{"audio":{"data":"","id":"audio_1","expires_at":1795794025,"url":"https://example.com/output.wav"},
                 "finish_reason":"stop"},"usage":{"input_tokens":11,"output_tokens":30,"total_tokens":41,"characters":21},
                 "request_id":"req-tts"}
                """));
        DashscopeTtsRequest request = new DashscopeTtsRequest();
        request.setModel("qwen-audio-3.1-tts-flash");
        request.setText("欢迎使用百炼语音合成。");
        request.setVoice("longanhuan_v3.1");
        request.setFormat("wav");
        request.setSampleRate(24000);
        request.setLanguageHints(List.of("zh"));

        DashscopeTtsResponse response = new DashscopeTtsService(support).synthesize(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/audio/tts/SpeechSynthesizer", recorded.getUrl().encodedPath());
        assertNull(recorded.getHeaders().get("X-DashScope-SSE"), "non-streaming must not set the SSE header");
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("qwen-audio-3.1-tts-flash", body.path("model").asText());
        JsonNode input = body.path("input");
        assertEquals("欢迎使用百炼语音合成。", input.path("text").asText());
        assertEquals("longanhuan_v3.1", input.path("voice").asText());
        assertEquals("wav", input.path("format").asText());
        assertEquals(24000, input.path("sample_rate").asInt());
        assertEquals("zh", input.path("language_hints").get(0).asText());
        assertTrue(body.get("parameters") == null, "TTS parameters belong inside input, not parameters");

        assertEquals("https://example.com/output.wav", response.getUrl());
        assertEquals("stop", response.getFinishReason());
        assertEquals(1795794025L, response.getExpiresAt());
        assertEquals(41, response.getUsage().get("total_tokens"));
    }

    @Test
    void ttsStreamForwardsSentenceSynthesisAudioChunksUntouched() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("""
                        data:{"output":{"type":"sentence-begin","original_text":"床前明月光"}}

                        data:{"output":{"type":"sentence-synthesis","audio":{"data":"QUJDREVG"}}}

                        data:{"output":{"type":"sentence-end","audio":{"data":""},"finish_reason":"null"},"usage":{"characters":5}}

                        data:{"output":{"finish_reason":"stop"},"usage":{"characters":10}}

                        """).build());
        DashscopeTtsRequest request = new DashscopeTtsRequest();
        request.setModel("cosyvoice-v3-flash");
        request.setText("床前明月光");
        request.setVoice("longanyang");
        request.setStream(true);
        List<String> events = new CopyOnWriteArrayList<>();

        AliyunSseSupport.StreamHandle handle = new DashscopeTtsService(support).synthesizeStream(request, events::add);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)));

        assertEquals("enable", server.takeRequest().getHeaders().get("X-DashScope-SSE"));
        assertEquals(4, events.size());
        assertTrue(events.get(1).contains("\"data\":\"QUJDREVG\""), "audio chunk must be passed through unchanged");
        assertTrue(events.get(3).contains("\"finish_reason\":\"stop\""));
        handle.close();
    }

    @Test
    void ttsValidationRejectsBitRateWithoutOpusAndOpusSampleRateMismatch() {
        DashscopeTtsService service = new DashscopeTtsService(support);

        DashscopeTtsRequest bitRateMp3 = ttsRequest();
        bitRateMp3.setFormat("mp3");
        bitRateMp3.setBitRate(64);
        assertKind(() -> service.synthesize(bitRateMp3));

        DashscopeTtsRequest opus44100 = ttsRequest();
        opus44100.setFormat("opus");
        opus44100.setSampleRate(44100);
        assertKind(() -> service.synthesize(opus44100));

        DashscopeTtsRequest badFormat = ttsRequest();
        badFormat.setFormat("flac");
        assertKind(() -> service.synthesize(badFormat));

        DashscopeTtsRequest twoHints = ttsRequest();
        twoHints.setLanguageHints(List.of("zh", "en"));
        assertKind(() -> service.synthesize(twoHints));
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── N6 audio generation ──────────────────────────────

    @Test
    void audioGenerationSendsTextPromptAndReferencesAndParsesDuration() throws Exception {
        server.enqueue(json("""
                {"request_id":"req-gen","output":{"finish_reason":"stop","audio":{"data":"","url":"https://example.com/generated.wav",
                 "id":"audio_gen","expires_at":1789616932,"duration":1.12}},"usage":{"duration":1}}
                """));
        DashscopeAudioGenerationRequest request = new DashscopeAudioGenerationRequest();
        request.setModel("qwen-audio-3.1-tts-next");
        request.setTextPrompt("@voice1 说：“今天阳光很好。”");
        request.setReferences(List.of(
                new DashscopeAudioGenerationRequest.Reference("https://a.example.com/ref1.wav", null),
                new DashscopeAudioGenerationRequest.Reference(null, "data:audio/wav;base64,QUJD")));
        request.setFormat("mp3");
        request.setSampleRate(44100);
        request.setChannels(1);

        DashscopeTtsResponse response = new DashscopeAudioGenerationService(support).generate(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/audio/tts/SpeechSynthesizer", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        JsonNode input = body.path("input");
        assertEquals("@voice1 说：“今天阳光很好。”", input.path("text_prompt").asText());
        assertEquals(2, input.path("references").size());
        assertEquals("https://a.example.com/ref1.wav", input.path("references").get(0).path("audio_url").asText());
        assertEquals("data:audio/wav;base64,QUJD", input.path("references").get(1).path("audio_data").asText());
        assertEquals("mp3", input.path("format").asText());
        assertEquals(1, input.path("channels").asInt());

        assertEquals("https://example.com/generated.wav", response.getUrl());
        assertEquals(1.12, response.getDuration());
        assertEquals(1, response.getUsage().get("duration"));
    }

    @Test
    void audioGenerationValidationRejectsOpusAndTooManyReferences() {
        DashscopeAudioGenerationService service = new DashscopeAudioGenerationService(support);

        DashscopeAudioGenerationRequest opus = generationRequest();
        opus.setFormat("opus");
        assertKind(() -> service.generate(opus));

        DashscopeAudioGenerationRequest tooMany = generationRequest();
        tooMany.setReferences(List.of(
                new DashscopeAudioGenerationRequest.Reference("https://a/1.wav", null),
                new DashscopeAudioGenerationRequest.Reference("https://a/2.wav", null),
                new DashscopeAudioGenerationRequest.Reference("https://a/3.wav", null),
                new DashscopeAudioGenerationRequest.Reference("https://a/4.wav", null)));
        assertKind(() -> service.generate(tooMany));

        DashscopeAudioGenerationRequest ambiguous = generationRequest();
        ambiguous.setReferences(List.of(new DashscopeAudioGenerationRequest.Reference("https://a/1.wav", "data:audio/wav;base64,QUJD")));
        assertKind(() -> service.generate(ambiguous));

        DashscopeAudioGenerationRequest badChannels = generationRequest();
        badChannels.setChannels(3);
        assertKind(() -> service.generate(badChannels));
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── fixtures ──────────────────────────────

    private DashscopeAsrFiletransService newFiletransService() {
        return new DashscopeAsrFiletransService(support, new DashscopeAudioTaskOwnership(support));
    }

    private DashscopeCaptionerService newCaptionerService() {
        DashscopeAudioTaskOwnership shared = new DashscopeAudioTaskOwnership(support);
        DashscopeAsrFiletransService filetrans = new DashscopeAsrFiletransService(support, shared);
        return new DashscopeCaptionerService(support, filetrans, shared);
    }

    private static DashscopeAsrFiletransRequest filetransRequest() {
        DashscopeAsrFiletransRequest request = new DashscopeAsrFiletransRequest();
        request.setModel("qwen-audio-3.1-asr-flash-filetrans");
        request.setFileUrls(List.of("https://a.example.com/long.wav"));
        return request;
    }

    private static DashscopeTtsRequest ttsRequest() {
        DashscopeTtsRequest request = new DashscopeTtsRequest();
        request.setModel("qwen-audio-3.1-tts-flash");
        request.setText("你好");
        request.setVoice("longanhuan_v3.1");
        return request;
    }

    private static DashscopeAudioGenerationRequest generationRequest() {
        DashscopeAudioGenerationRequest request = new DashscopeAudioGenerationRequest();
        request.setModel("qwen-audio-3.1-tts-next");
        request.setTextPrompt("你好");
        return request;
    }

    private static MockResponse json(String body) {
        return new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build();
    }

    private static void assertKind(org.junit.jupiter.api.function.Executable executable) {
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, executable).getKind());
    }
}
