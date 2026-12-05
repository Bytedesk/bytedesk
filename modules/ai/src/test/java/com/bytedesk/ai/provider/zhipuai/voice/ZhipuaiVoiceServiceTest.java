package com.bytedesk.ai.provider.zhipuai.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * {@link ZhipuaiVoiceService} 单元测试：覆盖官方参数约束校验，以及请求/响应 DTO 与智谱
 * snake_case 协议之间的序列化兼容性（不依赖网络）。
 */
class ZhipuaiVoiceServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ---------- validateClone ----------

    @Test
    void validateCloneShouldAcceptValidRequest() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        ZhipuaiVoiceService.validateClone(request);
    }

    @Test
    void validateCloneShouldRejectMissingVoiceName() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setVoiceName("  ");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateClone(request));
        assertEquals("voice_name must not be blank", e.getMessage());
    }

    @Test
    void validateCloneShouldRejectMissingInput() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setInput(null);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateClone(request));
        assertEquals("input must not be blank", e.getMessage());
    }

    @Test
    void validateCloneShouldRejectMissingFileId() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setFileId("");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateClone(request));
        assertEquals("file_id must not be blank", e.getMessage());
    }

    @Test
    void validateCloneShouldRejectShortRequestId() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setRequestId("abc");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateClone(request));
        assertTrue(e.getMessage().contains("request_id length"));
    }

    @Test
    void validateCloneShouldRejectLongRequestId() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setRequestId("x".repeat(65));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateClone(request));
        assertTrue(e.getMessage().contains("request_id length"));
    }

    @Test
    void validateCloneShouldAcceptBoundaryRequestId() {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        request.setRequestId("x".repeat(6));
        ZhipuaiVoiceService.validateClone(request);
        request.setRequestId("x".repeat(64));
        ZhipuaiVoiceService.validateClone(request);
    }

    // ---------- validateDelete ----------

    @Test
    void validateDeleteShouldRejectMissingVoice() {
        ZhipuaiVoiceDeleteRequest request = new ZhipuaiVoiceDeleteRequest();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateDelete(request));
        assertEquals("voice must not be blank", e.getMessage());
    }

    @Test
    void validateDeleteShouldAcceptValidRequest() {
        ZhipuaiVoiceDeleteRequest request = new ZhipuaiVoiceDeleteRequest();
        request.setVoice("voice_clone_20240315_143052_001");
        ZhipuaiVoiceService.validateDelete(request);
    }

    // ---------- validateVoiceType ----------

    @Test
    void validateVoiceTypeShouldAcceptOfficialPrivateAndBlank() {
        ZhipuaiVoiceService.validateVoiceType(null);
        ZhipuaiVoiceService.validateVoiceType("");
        ZhipuaiVoiceService.validateVoiceType(ZhipuaiVoiceService.VOICE_TYPE_OFFICIAL);
        ZhipuaiVoiceService.validateVoiceType(ZhipuaiVoiceService.VOICE_TYPE_PRIVATE);
    }

    @Test
    void validateVoiceTypeShouldRejectUnknownType() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiVoiceService.validateVoiceType("CUSTOM"));
        assertEquals("voiceType must be one of [OFFICIAL, PRIVATE]", e.getMessage());
    }

    // ---------- DTO <-> wire format ----------

    @Test
    void cloneRequestShouldSerializeToSnakeCaseAndOmitNulls() throws Exception {
        ZhipuaiVoiceCloneRequest request = validCloneRequest();
        JsonNode node = MAPPER.readTree(MAPPER.writeValueAsString(request));
        assertEquals("glm-tts-clone", node.get("model").asText());
        assertEquals("my_custom_voice_001", node.get("voice_name").asText());
        assertEquals("欢迎使用", node.get("input").asText());
        assertEquals("file_abc123", node.get("file_id").asText());
        // text / request_id 未设置，应被 @JsonInclude(NON_NULL) 省略
        assertTrue(node.get("text") == null || node.get("text").isNull());
        assertTrue(node.get("request_id") == null || node.get("request_id").isNull());
    }

    @Test
    void cloneResponseShouldDeserializeFromWireFormat() throws Exception {
        String json = """
                {"voice":"voice_clone_001","file_id":"file_xyz","file_purpose":"voice-clone-output","request_id":"req_001"}
                """;
        ZhipuaiVoiceCloneResponse response = MAPPER.readValue(json, ZhipuaiVoiceCloneResponse.class);
        assertEquals("voice_clone_001", response.getVoice());
        assertEquals("file_xyz", response.getFileId());
        assertEquals("voice-clone-output", response.getFilePurpose());
    }

    @Test
    void listResponseShouldDeserializeVoiceList() throws Exception {
        String json = """
                {"voice_list":[
                  {"voice":"voice_clone_001","voice_name":"my_custom_voice_001","voice_type":"PRIVATE",
                   "download_url":"https://example.com/a.mp3","create_time":"2024-03-15 14:30:52"},
                  {"voice":"tongtong","voice_name":"彤彤","voice_type":"OFFICIAL",
                   "download_url":"https://example.com/b.mp3","create_time":"2024-01-01 00:00:00"}
                ]}
                """;
        ZhipuaiVoiceListResponse response = MAPPER.readValue(json, ZhipuaiVoiceListResponse.class);
        assertEquals(2, response.getVoiceList().size());
        assertEquals("my_custom_voice_001", response.getVoiceList().get(0).getVoiceName());
        assertEquals("PRIVATE", response.getVoiceList().get(0).getVoiceType());
        assertEquals("彤彤", response.getVoiceList().get(1).getVoiceName());
        assertEquals("OFFICIAL", response.getVoiceList().get(1).getVoiceType());
    }

    @Test
    void deleteResponseShouldDeserializeFromWireFormat() throws Exception {
        String json = """
                {"voice":"voice_clone_001","update_time":"2024-03-15 14:30:52"}
                """;
        ZhipuaiVoiceDeleteResponse response = MAPPER.readValue(json, ZhipuaiVoiceDeleteResponse.class);
        assertEquals("voice_clone_001", response.getVoice());
        assertEquals("2024-03-15 14:30:52", response.getUpdateTime());
    }

    private static ZhipuaiVoiceCloneRequest validCloneRequest() {
        ZhipuaiVoiceCloneRequest request = new ZhipuaiVoiceCloneRequest();
        request.setVoiceName("my_custom_voice_001");
        request.setInput("欢迎使用");
        request.setFileId("file_abc123");
        return request;
    }
}
