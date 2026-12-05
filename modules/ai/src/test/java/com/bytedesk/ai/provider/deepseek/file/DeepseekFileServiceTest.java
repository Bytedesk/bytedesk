package com.bytedesk.ai.provider.deepseek.file;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * {@link DeepseekFileService} 单元测试：覆盖官方约束校验、multipart 字段顺序
 * （purpose 必须排在 file 之前）、列表查询参数与响应解析。
 */
class DeepseekFileServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String FILE_JSON = """
            {"id":"file-api-abc","object":"file","bytes":102400,"created_at":1700000000,
             "filename":"image.jpg","purpose":"user_data","expires_at":1700003600}
            """;

    private DeepseekProperties properties;

    private LlmProviderRestService llmProviderRestService;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekFileService service;

    @BeforeEach
    void setUp() {
        properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        llmProviderRestService = mock(LlmProviderRestService.class);
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekFileService(
                new DeepseekRestClientFactory(builder, new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties, llmProviderRestService));
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptMinimalUpload() {
        assertDoesNotThrow(() -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, null));
    }

    @Test
    void validateShouldRejectEmptyFile() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[0]), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, null));
    }

    @Test
    void validateShouldRejectUnknownPurpose() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.pdf",
                "ocr", null));
    }

    @Test
    void validateShouldRejectFilenameOver512Bytes() {
        String longName = "x".repeat(513) + ".png";
        assertThrows(IllegalArgumentException.class, () -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), longName,
                DeepseekFileService.PURPOSE_USER_DATA, null));
    }

    @Test
    void validateShouldEnforceExpiresRange() {
        assertDoesNotThrow(() -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, 3600L));
        assertDoesNotThrow(() -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, 2_592_000L));
        assertThrows(IllegalArgumentException.class, () -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, 3599L));
        assertThrows(IllegalArgumentException.class, () -> DeepseekFileService.validateUpload(
                new org.springframework.core.io.ByteArrayResource(new byte[] { 1 }), "a.png",
                DeepseekFileService.PURPOSE_USER_DATA, 2_592_001L));
    }

    @Test
    void listShouldRejectOutOfRangeLimitOrOrder() {
        assertThrows(IllegalArgumentException.class, () -> service.list(null, 0, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.list(null, 1001, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.list(null, 10, "random", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.list(null, 10, "asc", "ocr", null));
    }

    @Test
    void retrieveAndDeleteShouldRejectBlankFileId() {
        assertThrows(IllegalArgumentException.class, () -> service.retrieve(" ", null));
        assertThrows(IllegalArgumentException.class, () -> service.delete("", null));
    }

    // ────────────────────────────── multipart order ──────────────────────────────

    @Test
    void uploadShouldPlacePurposeBeforeFileAndIncludeExpiresFields() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/files"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(request -> {
                    String body = request.getBody().toString();
                    int purposeIndex = body.indexOf("name=\"purpose\"");
                    int anchorIndex = body.indexOf("name=\"expires_after[anchor]\"");
                    int secondsIndex = body.indexOf("name=\"expires_after[seconds]\"");
                    int fileIndex = body.indexOf("name=\"file\"");
                    assertTrue(purposeIndex >= 0, "purpose part missing");
                    assertTrue(fileIndex >= 0, "file part missing");
                    assertTrue(purposeIndex < fileIndex, "purpose must precede file (official requirement)");
                    assertTrue(anchorIndex > purposeIndex && anchorIndex < fileIndex,
                            "expires_after[anchor] must sit between purpose and file");
                    assertTrue(secondsIndex > anchorIndex && secondsIndex < fileIndex,
                            "expires_after[seconds] must sit between anchor and file");
                    assertTrue(body.contains("created_at"), "anchor value must be created_at");
                    assertTrue(body.contains("3600"), "seconds value must be forwarded");
                })
                .andRespond(withSuccess(FILE_JSON, MediaType.APPLICATION_JSON));

        DeepseekFileObject result = service.upload(
                new org.springframework.core.io.ByteArrayResource("img".getBytes(StandardCharsets.UTF_8)),
                "image.jpg", DeepseekFileService.PURPOSE_USER_DATA, 3600L, null);

        assertEquals("file-api-abc", result.getId());
        assertEquals("file", result.getObject());
        assertEquals(102400L, result.getBytes());
        assertEquals(1700000000L, result.getCreatedAt());
        assertEquals("image.jpg", result.getFilename());
        assertEquals("user_data", result.getPurpose());
        assertEquals(1700003600L, result.getExpiresAt());
        server.verify();
    }

    @Test
    void uploadShouldOmitExpiresFieldsWhenNotProvided() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/files"))
                .andExpect(request -> {
                    String body = request.getBody().toString();
                    assertTrue(!body.contains("expires_after"), "expires_after must be omitted when null");
                })
                .andRespond(withSuccess(FILE_JSON.replace(",\"expires_at\":1700003600", ""),
                        MediaType.APPLICATION_JSON));

        DeepseekFileObject result = service.upload(
                new org.springframework.core.io.ByteArrayResource("doc".getBytes(StandardCharsets.UTF_8)),
                "doc.pdf", DeepseekFileService.PURPOSE_TEXT_RECOGNITION, null, null);

        assertNull(result.getExpiresAt());
        server.verify();
    }

    // ────────────────────────────── list / retrieve / delete ──────────────────────────────

    @Test
    void listShouldBuildQueryWithDefaultsAndParseResponse() {
        server.expect(requestTo("https://api.deepseek.com/files?limit=1000&order=asc"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"object":"list","data":[%s],"first_id":"file-api-abc","last_id":"file-api-abc","has_more":false}
                        """.formatted(FILE_JSON.replace("\n", "").replace(" ", "")), MediaType.APPLICATION_JSON));

        DeepseekFileListResponse result = service.list(null, null, null, null, null);

        assertEquals("list", result.getObject());
        assertEquals(1, result.getData().size());
        assertEquals("file-api-abc", result.getFirstId());
        assertEquals("file-api-abc", result.getLastId());
        assertEquals(Boolean.FALSE, result.getHasMore());
        assertEquals("file-api-abc", result.getData().get(0).getId());
        server.verify();
    }

    @Test
    void listShouldForwardAllQueryParams() {
        server.expect(requestTo(
                "https://api.deepseek.com/files?limit=20&order=desc&after=file-api-abc&purpose=user_data"))
                .andRespond(withSuccess("{\"object\":\"list\",\"data\":[],\"has_more\":true}",
                        MediaType.APPLICATION_JSON));

        DeepseekFileListResponse result = service.list("file-api-abc", 20, "desc", "user_data", null);

        assertEquals(Boolean.TRUE, result.getHasMore());
        assertTrue(result.getData().isEmpty());
        server.verify();
    }

    @Test
    void retrieveShouldParseFileObject() {
        server.expect(requestTo("https://api.deepseek.com/files/file-api-abc"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(FILE_JSON, MediaType.APPLICATION_JSON));

        DeepseekFileObject result = service.retrieve("file-api-abc", null);

        assertEquals("file-api-abc", result.getId());
        assertEquals("image.jpg", result.getFilename());
        server.verify();
    }

    @Test
    void deleteShouldReturnDeletedFlag() {
        server.expect(requestTo("https://api.deepseek.com/files/file-api-abc"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess(
                        "{\"id\":\"file-api-abc\",\"object\":\"file\",\"deleted\":true}",
                        MediaType.APPLICATION_JSON));

        DeepseekFileDeletedResponse result = service.delete("file-api-abc", null);

        assertEquals("file-api-abc", result.getId());
        assertEquals(Boolean.TRUE, result.getDeleted());
        server.verify();
    }

    // ────────────────────────────── providerUid ──────────────────────────────

    @Test
    void uploadShouldUseProviderCredentialsWhenProviderUidGiven() {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setType("deepseek");
        provider.setApiKey("sk-provider");
        provider.setBaseUrl("https://proxy.example.com/v1/");
        when(llmProviderRestService.findByUid("p1")).thenReturn(Optional.of(provider));
        server.expect(requestTo("https://proxy.example.com/files"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-provider"))
                .andRespond(withSuccess(FILE_JSON, MediaType.APPLICATION_JSON));

        DeepseekFileObject result = service.upload(
                new org.springframework.core.io.ByteArrayResource("x".getBytes(StandardCharsets.UTF_8)),
                "x.png", DeepseekFileService.PURPOSE_USER_DATA, null, "p1");

        assertEquals("file-api-abc", result.getId());
        server.verify();
    }

    @Test
    void uploadShouldRejectNonDeepseekProviderUid() {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setType("openai");
        when(llmProviderRestService.findByUid("p1")).thenReturn(Optional.of(provider));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.upload(
                new org.springframework.core.io.ByteArrayResource("x".getBytes(StandardCharsets.UTF_8)),
                "x.png", DeepseekFileService.PURPOSE_USER_DATA, null, "p1"));

        assertTrue(e.getMessage().contains("not a deepseek provider"));
        org.mockito.Mockito.verify(llmProviderRestService).findByUid(anyString());
    }

    @Test
    void listShouldPropagateUpstreamErrorAsApiException() {
        server.expect(requestTo("https://api.deepseek.com/files?limit=1000&order=asc"))
                .andRespond(request -> new org.springframework.mock.http.client.MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Invalid Authentication\",\"type\":\"authentication_error\",\"code\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        org.springframework.http.HttpStatus.UNAUTHORIZED));

        DeepseekApiException e = assertThrows(DeepseekApiException.class, () -> service.list(null, null, null, null, null));

        assertEquals(401, e.getStatus());
        assertEquals("Invalid Authentication", e.getMessage());
    }

    @SuppressWarnings("unused")
    private static MockMultipartFile multipart(String name, byte[] content) {
        return new MockMultipartFile(name, name, MediaType.APPLICATION_OCTET_STREAM_VALUE, content);
    }

    @SuppressWarnings("unused")
    private static String json(Object value) throws Exception {
        return MAPPER.writeValueAsString(value);
    }
}
