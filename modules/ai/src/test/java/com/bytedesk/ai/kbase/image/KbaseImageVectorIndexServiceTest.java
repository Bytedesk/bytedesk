package com.bytedesk.ai.kbase.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;
import org.springframework.util.MimeTypeUtils;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.VectorSpaceId;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsEntity;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsKbaseVectorStoreResolver;
import com.bytedesk.ai.kbase.image.KbaseImageVectorIndexService.Outcome;
import com.bytedesk.kbase.kbase.KbaseEntity;
import com.bytedesk.kbase.kbase.KbaseRestService;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.AuthorizedImage;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.ImageNotAllowedException;
import com.bytedesk.kbase.llm_file.image.FileImageVectorEntity;
import com.bytedesk.kbase.llm_file.image.FileImageVectorService;
import com.bytedesk.kbase.llm_file.image.ImageVectorStatusEnum;
import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRestService;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;

/** 真实 upsert + 回查路径（SimpleVectorStore 与 ES 共享同一基类 upsert 实现），上游用 MockWebServer。 */
class KbaseImageVectorIndexServiceTest {

    private static final int DIMENSIONS = 3;

    private static final String MODEL = "vision-model";

    private MockWebServer server;

    private MockEnvironment environment;

    private FileImageVectorService taskService;

    private UploadRestService uploadRestService;

    private KbaseRestService kbaseRestService;

    private EmbeddingSettingsKbaseVectorStoreResolver storeResolver;

    private AuthorizedImageReader imageReader;

    private FileImageVectorEntity task;

    private KbaseImageVectorIndexService service;

    /** 捕获 upsert 的 EmbeddedDocument，供回查与断言。 */
    private org.springframework.ai.vectorstore.EmbeddedDocument upserted;

    private VectorStore store;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        environment = new MockEnvironment();
        taskService = mock(FileImageVectorService.class);
        uploadRestService = mock(UploadRestService.class);
        kbaseRestService = mock(KbaseRestService.class);
        storeResolver = mock(EmbeddingSettingsKbaseVectorStoreResolver.class);
        imageReader = mock(AuthorizedImageReader.class);
        service = new KbaseImageVectorIndexService(taskService, imageReader,
                new MultimodalEmbeddingModelFactory(RestClient.builder(), environment),
                storeResolver, kbaseRestService, uploadRestService);
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void indexesImageThroughUpsertWithStableDocIdAndConfirmsByProbe() throws Exception {
        String spaceTag = "volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1";
        task = task(spaceTag, ImageVectorStatusEnum.NEW);
        stubLookups();
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenReturn(new AuthorizedImage(png(), MimeTypeUtils.parseMimeType("image/png"), "abc:123"));
        store = storeEmulatingQueryEmbeddingSearch();
        when(storeResolver.buildMultimodalVectorStore(any(), any())).thenReturn(store);
        when(taskService.markSuccess(eq("t"), anyString(), eq(DIMENSIONS), anyString(), anyString()))
                .thenReturn(true);
        server.enqueue(vector("[0.1,0.2,0.3]"));

        EmbeddingSettingsEntity settings = settings("volcengine", server.url("/api/v3").toString());

        Outcome outcome = service.index("t", settings);

        assertEquals(Outcome.INDEXED, outcome);
        verify(taskService).markSuccess(eq("t"), anyString(), eq(DIMENSIONS), eq("abc:123"), eq("image/png"));
        String docId = KbaseImageVectorIndexService.docId(task, new VectorSpaceId("volcengine", MODEL, DIMENSIONS, "ark-multimodal-v1"));
        assertTrue(docId.startsWith("image_up-1_"));
        // upsert 路径不调上游做文本 embed：MockWebServer 只收到 1 次图片请求
        assertEquals(1, server.getRequestCount());
        var request = server.takeRequest();
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(request.getBody().utf8());
        assertEquals(MODEL, body.path("model").asText());
        assertEquals("image_url", body.at("/input/0/type").asText());
        assertTrue(body.at("/input/0/image_url/url").asText().startsWith("data:image/png;base64,"));
        // 写入的是预计算向量；文档 text 是文件名，不是图片描述
        assertNotNull(upserted);
        assertArrayEquals(new float[] { 0.1f, 0.2f, 0.3f }, upserted.embedding());
        assertEquals(docId, upserted.document().getId());
        assertEquals("cat.png", upserted.document().getText());
        var metadata = upserted.document().getMetadata();
        assertEquals("IMAGE", metadata.get("sourceType"));
        assertEquals("kb-1", metadata.get("kbUid"));
        assertEquals("org-1", metadata.get("orgUid"));
        assertEquals(spaceTag, metadata.get("spaceTag"));
        assertEquals("abc:123", metadata.get("contentVersion"));
        assertEquals("image/png", metadata.get("mimeType"));
    }

    @Test
    void removesVectorWhenTaskWasCancelledDuringIndexing() throws Exception {
        String spaceTag = "volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1";
        task = task(spaceTag, ImageVectorStatusEnum.NEW);
        stubLookups();
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenReturn(new AuthorizedImage(png(),
                MimeTypeUtils.parseMimeType("image/png"), "abc:123"));
        store = storeEmulatingQueryEmbeddingSearch();
        when(storeResolver.buildMultimodalVectorStore(any(), any())).thenReturn(store);
        when(taskService.markSuccess(eq("t"), anyString(), eq(DIMENSIONS), anyString(), anyString()))
                .thenReturn(false);
        server.enqueue(vector("[0.1,0.2,0.3]"));

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.SKIPPED, outcome);
        verify(store).delete(anyList());
    }

    @Test
    void rejectsTaskFromDifferentVectorSpaceBeforeCallingUpstream() {
        task = task("dashscope|other|" + DIMENSIONS + "|x", ImageVectorStatusEnum.NEW);
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.FAILED, outcome);
        verify(taskService).markError(eq("t"), eq("Task belongs to a different vector space"));
        assertEquals(0, server.getRequestCount());
        verify(imageReader, never()).read(anyString(), anyString());
    }

    @Test
    void imageNotAllowedIsRecordedVerbatimAndUpstreamIsNotCalled() {
        task = task("volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1", ImageVectorStatusEnum.NEW);
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenThrow(new ImageNotAllowedException("Upload does not belong to the knowledge base"));

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.FAILED, outcome);
        verify(taskService).markError("t", "Upload does not belong to the knowledge base");
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void providerErrorIsSanitizedWithoutResponseBody() {
        task = task("volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1", ImageVectorStatusEnum.NEW);
        stubLookups();
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenReturn(new AuthorizedImage(png(), MimeTypeUtils.parseMimeType("image/png"), "abc:123"));
        server.enqueue(new MockResponse.Builder().code(401).body("secret-key rejected").build());

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.FAILED, outcome);
        verify(taskService).markError("t", "Volcengine returned HTTP 401 for multimodal embedding");
        verify(taskService, never()).markSuccess(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void unconfirmedWriteIsRecordedAsErrorNotSuccess() {
        String spaceTag = "volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1";
        task = task(spaceTag, ImageVectorStatusEnum.NEW);
        stubLookups();
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenReturn(new AuthorizedImage(png(), MimeTypeUtils.parseMimeType("image/png"), "abc:123"));
        store = mock(VectorStore.class);
        when(storeResolver.buildMultimodalVectorStore(any(), any())).thenReturn(store);
        when(store.similaritySearch(any(float[].class), any())).thenReturn(List.of());
        server.enqueue(vector("[0.1,0.2,0.3]"));

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.FAILED, outcome);
        verify(store).upsert(any());
        verify(taskService).markError("t", "Written vector was not found in the target index");
        verify(taskService, never()).markSuccess(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void storeWithoutQueryEmbeddingSearchFailsInsteadOfFallingBackToTextSearch() {
        String spaceTag = "volcengine|" + MODEL + "|" + DIMENSIONS + "|ark-multimodal-v1";
        task = task(spaceTag, ImageVectorStatusEnum.NEW);
        stubLookups();
        when(taskService.claimForProcessing("t")).thenReturn(Optional.of(task));
        when(imageReader.read("up-1", "kb-1")).thenReturn(new AuthorizedImage(png(), MimeTypeUtils.parseMimeType("image/png"), "abc:123"));
        store = mock(VectorStore.class, invocation -> {
            // 模拟 VectorStore 默认行为：float[] 检索不受支持；其余返回 null/空
            if (invocation.getMethod().getName().equals("similaritySearch")
                    && invocation.getArguments().length == 2
                    && invocation.getArguments()[0] instanceof float[]) {
                throw new UnsupportedOperationException("query embedding search is not supported");
            }
            return null;
        });
        when(storeResolver.buildMultimodalVectorStore(any(), any())).thenReturn(store);
        server.enqueue(vector("[0.1,0.2,0.3]"));

        Outcome outcome = service.index("t", settings("volcengine", server.url("/api/v3").toString()));

        assertEquals(Outcome.FAILED, outcome);
        verify(taskService).markError(eq("t"), anyString());
        verify(store, never()).similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class));
        verify(taskService, never()).markSuccess(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void skipsWhenTaskCannotBeClaimed() {
        when(taskService.claimForProcessing("t")).thenReturn(Optional.empty());

        assertEquals(Outcome.SKIPPED, service.index("t", settings("volcengine", server.url("/api/v3").toString())));
        assertEquals(0, server.getRequestCount());
        verify(taskService, never()).markError(anyString(), anyString());
    }

    @Test
    void sanitizeKeepsInvalidVectorReasonButHidesPaths() {
        assertEquals("DashScope returned dimension 2 but 3 was configured",
                KbaseImageVectorIndexService.sanitize(new com.bytedesk.ai.embedding.MultimodalEmbeddingModel.InvalidVectorException(
                        "DashScope returned dimension 2 but 3 was configured")));
        assertEquals("Indexing failed: RuntimeException",
                KbaseImageVectorIndexService.sanitize(new RuntimeException("/var/data/secret.png missing")));
        // 无 message 的异常不得抛 NPE，且仍按类别脱敏
        assertEquals("Indexing failed: IllegalStateException",
                KbaseImageVectorIndexService.sanitize(new IllegalStateException()));
        // 安全短消息（不含路径）的 IllegalStateException 保留原文，便于排障
        assertEquals("Task belongs to a different vector space",
                KbaseImageVectorIndexService.sanitize(new IllegalStateException("Task belongs to a different vector space")));
    }

    // ───────────────────────── helpers ─────────────────────────

    /** 模拟支持 query-embedding 检索的 store（ES 语义）：upsert 落内存，float[] 检索按 ID 过滤返回。 */
    private VectorStore storeEmulatingQueryEmbeddingSearch() {
        VectorStore mockStore = mock(VectorStore.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            List<?> documents = invocation.getArgument(0, List.class);
            upserted = (org.springframework.ai.vectorstore.EmbeddedDocument) documents.get(0);
            return null;
        }).when(mockStore).upsert(any());
        when(mockStore.similaritySearch(any(float[].class), any())).thenAnswer(invocation -> {
            float[] query = invocation.getArgument(0);
            if (upserted == null || !java.util.Arrays.equals(query, upserted.embedding())) {
                return List.of();
            }
            return List.of(upserted.document());
        });
        return mockStore;
    }

    private void stubLookups() {
        when(uploadRestService.findByUid("up-1")).thenReturn(Optional.of(upload("up-1", "kb-1", "org-1", "cat.png")));
        when(kbaseRestService.findByUid("kb-1")).thenReturn(Optional.of(kbase("kb-1", "org-1")));
    }

    private static FileImageVectorEntity task(String spaceTag, ImageVectorStatusEnum status) {
        return FileImageVectorEntity.builder().uid("t").uploadUid("up-1").kbUid("kb-1").spaceTag(spaceTag)
                .orgUid("org-1").status(status.name()).build();
    }

    private static UploadEntity upload(String uid, String kbUid, String orgUid, String fileName) {
        UploadEntity upload = new UploadEntity();
        upload.setUid(uid);
        upload.setKbUid(kbUid);
        upload.setOrgUid(orgUid);
        upload.setFileName(fileName);
        upload.setFileUrl("https://files.example.com/2026/12/18/cat.png");
        return upload;
    }

    private static KbaseEntity kbase(String uid, String orgUid) {
        KbaseEntity kbase = new KbaseEntity();
        kbase.setUid(uid);
        kbase.setOrgUid(orgUid);
        return kbase;
    }

    private EmbeddingSettingsEntity settings(String provider, String baseUrl) {
        return EmbeddingSettingsEntity.builder()
                .type("KBASE").embeddingMode("MULTIMODAL").provider(provider).model(MODEL)
                .baseUrl(baseUrl).apiKey("test-key").dimensions(DIMENSIONS)
                .vectorStoreIndexName("kbase_image_test").vectorStoreDimensions(DIMENSIONS).build();
    }

    private static MockResponse vector(String json) {
        return new MockResponse.Builder().setHeader("Content-Type", "application/json")
                .body("{\"data\":{\"embedding\":" + json + "}}").build();
    }

    private static byte[] png() {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
