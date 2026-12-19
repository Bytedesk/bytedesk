package com.bytedesk.kbase.llm_file.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRestService;
import com.bytedesk.core.upload.UploadTypeEnum;
import com.bytedesk.kbase.kbase.KbaseEntity;
import com.bytedesk.kbase.kbase.KbaseRestService;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.AuthorizedImage;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.ImageNotAllowedException;

class AuthorizedImageReaderTest {

    private final UploadRestService uploadRestService = mock(UploadRestService.class);

    private final KbaseRestService kbaseRestService = mock(KbaseRestService.class);

    private final AuthorizedImageReader reader = new AuthorizedImageReader(uploadRestService, kbaseRestService);

    private UploadEntity upload;

    private byte[] png;

    @BeforeEach
    void setUp() throws IOException {
        png = png(4, 3);
        upload = new UploadEntity();
        upload.setUid("up-1");
        upload.setFileName("photo.png");
        upload.setType(UploadTypeEnum.LLM_FILE.name());
        upload.setKbUid("kb-1");
        upload.setOrgUid("org-1");
        KbaseEntity kbase = new KbaseEntity();
        kbase.setUid("kb-1");
        kbase.setOrgUid("org-1");
        when(uploadRestService.findByUid("up-1")).thenReturn(Optional.of(upload));
        when(kbaseRestService.findByUid("kb-1")).thenReturn(Optional.of(kbase));
        when(uploadRestService.loadAsResource(any(UploadEntity.class))).thenReturn(new ByteArrayResource(png));
    }

    @Test
    void readsRealPngAndDerivesMimeTypeFromSignatureNotFileName() {
        upload.setFileName("photo.txt");
        upload.setFileType("text/plain");

        AuthorizedImage image = reader.read("up-1", "kb-1");

        assertEquals("image/png", image.mimeType().toString());
        assertArrayEquals(png, image.data());
        // contentVersion = 24 位 hex（SHA-256 前 12 字节） + ":" + 字节数
        String[] version = image.contentVersion().split(":");
        assertEquals(2, version.length);
        assertTrue(version[0].matches("[0-9a-f]{24}"));
        assertEquals(String.valueOf(png.length), version[1]);
    }

    @Test
    void rejectsContentWhoseSignatureIsNotAnAllowedImage() throws IOException {
        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenReturn(new ByteArrayResource("%PDF-1.7 not an image".getBytes()));
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenReturn(new ByteArrayResource("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes()));
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        when(uploadRestService.loadAsResource(any(UploadEntity.class))).thenReturn(new ByteArrayResource(new byte[0]));
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));
    }

    @Test
    void rejectsFakePngHeaderWithTruncatedBody() {
        byte[] fake = new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 };
        when(uploadRestService.loadAsResource(any(UploadEntity.class))).thenReturn(new ByteArrayResource(fake));

        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));
    }

    @Test
    void rejectsImageOverByteLimitBeforeDecoding() {
        byte[] oversized = new byte[(int) AuthorizedImageReader.MAX_IMAGE_BYTES + 1];
        System.arraycopy(png, 0, oversized, 0, png.length);
        when(uploadRestService.loadAsResource(any(UploadEntity.class))).thenReturn(new ByteArrayResource(oversized));

        ImageNotAllowedException error = assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        assertTrue(error.getMessage().contains("exceeds"));
    }

    @Test
    void webpSignatureIsAcceptedWithoutLocalDecoding() {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(), 0, webp, 8, 4);
        when(uploadRestService.loadAsResource(any(UploadEntity.class))).thenReturn(new ByteArrayResource(webp));

        AuthorizedImage image = reader.read("up-1", "kb-1");

        assertEquals("image/webp", image.mimeType().toString());
        assertEquals(64, image.size());
    }

    @Test
    void ftypDetectionAcceptsHeicButRejectsOtherIsoBmffBrands() {
        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenReturn(new ByteArrayResource(ftyp("heic")));
        assertEquals("image/heic", reader.read("up-1", "kb-1").mimeType().toString());

        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenReturn(new ByteArrayResource(ftyp("isom")));
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));
    }

    @Test
    void ownershipChecksRejectForeignDeletedAndNonKbaseUploads() {
        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenAnswer(invocation -> new ByteArrayResource(png));

        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-other"));

        upload.setType(UploadTypeEnum.LLM.name());
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));
        upload.setType(UploadTypeEnum.LLM_FILE.name());

        KbaseEntity foreign = new KbaseEntity();
        foreign.setUid("kb-1");
        foreign.setOrgUid("org-2");
        when(kbaseRestService.findByUid("kb-1")).thenReturn(Optional.of(foreign));
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        when(kbaseRestService.findByUid("kb-1")).thenReturn(Optional.empty());
        assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        when(uploadRestService.findByUid(anyString())).thenReturn(Optional.empty());
        assertThrows(ImageNotAllowedException.class, () -> reader.read("missing", "kb-1"));

        verify(uploadRestService, never()).loadAsResource(any(UploadEntity.class));
    }

    @Test
    void storageFailureIsWrappedWithoutLeakingPath() {
        when(uploadRestService.loadAsResource(any(UploadEntity.class)))
                .thenThrow(new RuntimeException("/var/data/2026/12/18/secret.png"));

        ImageNotAllowedException error = assertThrows(ImageNotAllowedException.class, () -> reader.read("up-1", "kb-1"));

        assertEquals("Image could not be loaded from storage", error.getMessage());
    }

    @Test
    void readResourceAcceptsRealJpegAndRejectsNonImage() throws IOException {
        byte[] jpeg = jpeg(2, 2);
        Resource jpegResource = new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return "x.bin";
            }
        };
        assertEquals("image/jpeg", reader.read(jpegResource).mimeType().toString());
        assertThrows(ImageNotAllowedException.class, () -> reader.read(new ByteArrayResource("hello".getBytes())));
    }

    private static byte[] png(int width, int height) throws IOException {
        return image("png", width, height);
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        return image("jpg", width, height);
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(buffered, format, out);
        return out.toByteArray();
    }

    private static byte[] ftyp(String brand) {
        byte[] header = new byte[24];
        header[3] = 24;
        System.arraycopy("ftyp".getBytes(), 0, header, 4, 4);
        System.arraycopy(brand.getBytes(), 0, header, 8, 4);
        return header;
    }
}
