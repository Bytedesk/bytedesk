package com.bytedesk.core.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import com.bytedesk.core.upload.storage.UploadStorageException;

class UploadValidationServiceTest {

    private UploadSecurityConfig config;

    private UploadSecurityLogger logger;

    private UploadVirusScanService virusScanService;

    private UploadValidationService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        config = new UploadSecurityConfig();
        config.setEnableImageValidation(true);
        logger = mock(UploadSecurityLogger.class);
        virusScanService = mock(UploadVirusScanService.class);
        service = new UploadValidationService(config, logger, virusScanService);
    }

    @Test
    void rejectsJspxBeforeAnyStorage() {
        MockMultipartFile file = new MockMultipartFile("file", "exec94943.jspx", "application/octet-stream",
            "<jsp:root/>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.validate(file, new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class)
            .satisfies(e -> assertThat(((UploadStorageException) e).getCode()).isEqualTo(415));
        verify(logger).logSecurityThreat(eq(file), any(), eq("ACTIVE_CONTENT"), anyString(), isNull());
    }

    @Test
    void rejectsExtensionOutsideAllowList() {
        MockMultipartFile file = new MockMultipartFile("file", "notes.xyz", "text/plain", "hi".getBytes());
        assertThatThrownBy(() -> service.validate(file, new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class)
            .satisfies(e -> assertThat(((UploadStorageException) e).getCode()).isEqualTo(415));
    }

    @Test
    void rejectsHtmlDisguisedAsJpg() {
        MockMultipartFile file = new MockMultipartFile("file", "evil.jpg", "image/jpeg",
            "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.validate(file, new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class)
            .satisfies(e -> assertThat(((UploadStorageException) e).getCode()).isEqualTo(422));
        verify(logger).logSecurityThreat(eq(file), any(), anyString(), anyString(), isNull());
    }

    @Test
    void acceptsRealPngAndRenamesFile() throws IOException {
        // 使用 1x1 真实 PNG
        byte[] realPng = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=");
        MockMultipartFile file = new MockMultipartFile("file", "photo.PNG", "image/png", realPng);
        UploadValidationService.ValidatedUpload result = service.validate(file, new UploadRequest(), null);
        assertThat(result.safeFileName()).endsWith(".png").isNotEqualTo("photo.PNG");
        assertThat(result.contentType()).isEqualTo("image/png");
        assertThat(result.extension()).isEqualTo("png");
        verify(virusScanService).scan(eq(file), anyString());
    }

    @Test
    void rejectsOversizedFile() {
        config.setMaxFileSize(3);
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "abcd".getBytes());
        assertThatThrownBy(() -> service.validate(file, new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class)
            .satisfies(e -> assertThat(((UploadStorageException) e).getCode()).isEqualTo(413));
    }

    @Test
    void virusScannerFailureIsFailClosed() throws Exception {
        config.setEnableVirusScan(true);
        doThrow(new RuntimeException("scanner down")).when(virusScanService).scan(any(MockMultipartFile.class), anyString());
        byte[] realPng = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", realPng);
        assertThatThrownBy(() -> service.validate(file, new UploadRequest(), null))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void streamValidationUsesSamePolicy() {
        assertThatThrownBy(() -> service.validateStream(
            new ByteArrayInputStream("x".getBytes()), 1, "shell.jspx", new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class);
        assertThatThrownBy(() -> service.validateStream(
            new ByteArrayInputStream("x".getBytes()), 1, "a.xyz", new UploadRequest(), null))
            .isInstanceOf(UploadStorageException.class);
        UploadValidationService.ValidatedUpload ok = service.validateStream(
            new ByteArrayInputStream("hello".getBytes()), 5, "note.txt", new UploadRequest(), null);
        assertThat(ok.safeFileName()).endsWith(".txt");
    }

    @Test
    void localImportOnlyAcceptsTempDirFiles() throws IOException {
        // @TempDir 本身位于 java.io.tmpdir 下，因此"外部"文件需放在 target/ 下
        Path outside = Files.writeString(Path.of("target", "outside-not-in-tmpdir.txt"), "hello");
        try {
            com.bytedesk.core.config.properties.BytedeskProperties props =
                new com.bytedesk.core.config.properties.BytedeskProperties();
            UploadRestService restService = new UploadRestService(
                tempDir.resolve("uploads"), null, null, null, props, null, config, logger, service, null, null);

            assertThatThrownBy(() -> restService.storeLocalFile(outside.toFile(), "note.txt", null, null))
                .isInstanceOf(UploadStorageException.class)
                .hasMessageContaining("路径");
            verify(logger).logSecurityThreat(isNull(), isNull(), eq("LOCAL_PATH_BLOCKED"), anyString(), isNull());
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    void localImportAcceptsTempDirFileInsideTmp() throws IOException {
        Path inside = Files.createTempFile("bytedesk-test-", ".txt");
        Files.writeString(inside, "hello");
        try {
            com.bytedesk.core.config.properties.BytedeskProperties props =
                new com.bytedesk.core.config.properties.BytedeskProperties();
            props.getUpload().setUrl("http://127.0.0.1:9003");
            UploadRestService restService = new UploadRestService(
                tempDir.resolve("uploads"), null, null, null, props, null, config, logger, service, null, null);
            String url = restService.storeLocalFile(inside.toFile(), "note.txt", null, null);
            assertThat(url).startsWith("http://127.0.0.1:9003/file/").endsWith(".txt");
        } finally {
            Files.deleteIfExists(inside);
        }
    }
}
