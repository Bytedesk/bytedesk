/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.kbase.llm_file.image;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRestService;
import com.bytedesk.core.upload.UploadTypeEnum;
import com.bytedesk.core.utils.BdUploadUtils;
import com.bytedesk.kbase.kbase.KbaseEntity;
import com.bytedesk.kbase.kbase.KbaseRestService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 从<b>已授权</b>的上传记录读取图片内容（规划 §5.2）。
 *
 * <p>只接受 {@code uploadUid + kbUid}，不接收 URL 或服务端路径。读取前核对：上传记录存在且未删除、类型为
 * {@code LLM_FILE}、归属同一知识库、知识库存在且未删除、组织一致。不信任 {@code FileEntity.fileUrl}；
 * 以 {@link UploadRestService#loadAsResource(UploadEntity)} 读取，MIME 由<b>内容签名</b>判定而非扩展名，
 * 并施加字节上限与解码像素上限。无法本地解码的格式（WebP/HEIC 等，无 ImageIO 插件）不做像素校验，
 * 仅靠字节上限约束——上游供应商自行解码，不会消耗本地内存。</p>
 *
 * <p>本类不做访问授权判定（当前用户能否读该文件），那是调用方在请求上下文中的职责；在异步任务里，
 * 授权来自任务创建时已校验的资源归属。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthorizedImageReader {

    /** 单张图片字节上限；Base64 后约 ×1.37，控制在常见供应商 10MB 请求体限制内。 */
    public static final long MAX_IMAGE_BYTES = 6L * 1024 * 1024;

    /** 与 {@code UploadValidationService} 一致的解码像素上限，防止压缩炸弹。 */
    static final long MAX_IMAGE_PIXELS = 40_000_000L;

    /** 允许送入多模态模型的签名 MIME；其余（SVG/PSD/RAW 等）一律拒绝。 */
    private static final Set<String> ALLOWED_MIME = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/bmp", "image/webp", "image/tiff", "image/heic");

    /** 本地 ImageIO 可读取尺寸的格式。 */
    private static final Set<String> LOCALLY_DECODABLE = Set.of("image/jpeg", "image/png", "image/gif", "image/bmp");

    /** 读取结果：内容 + 真实 MIME + 可用于幂等键的内容版本。 */
    public record AuthorizedImage(byte[] data, MimeType mimeType, String contentVersion) {

        public int size() {
            return data.length;
        }
    }

    private final UploadRestService uploadRestService;

    private final KbaseRestService kbaseRestService;

    /**
     * 读取属于知识库 {@code kbUid} 的图片上传 {@code uploadUid}。
     *
     * @throws IllegalArgumentException 参数或归属不满足
     * @throws ImageNotAllowedException 内容不是允许的图片、超限或不可读
     */
    public AuthorizedImage read(String uploadUid, String kbUid) {
        Assert.hasText(uploadUid, "uploadUid must not be blank");
        Assert.hasText(kbUid, "kbUid must not be blank");

        UploadEntity upload = uploadRestService.findByUid(uploadUid)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ImageNotAllowedException("Upload not found: " + uploadUid));
        requireBelongsToKbase(upload, kbUid);

        Resource resource;
        try {
            resource = uploadRestService.loadAsResource(upload);
        } catch (RuntimeException e) {
            throw new ImageNotAllowedException("Image could not be loaded from storage", e);
        }
        try {
            return read(resource);
        } catch (IOException e) {
            throw new ImageNotAllowedException("Image could not be read from storage", e);
        }
    }

    private void requireBelongsToKbase(UploadEntity upload, String kbUid) {
        if (!UploadTypeEnum.LLM_FILE.name().equalsIgnoreCase(upload.getType())) {
            throw new ImageNotAllowedException("Upload is not a knowledge base file");
        }
        if (!kbUid.equals(upload.getKbUid())) {
            throw new ImageNotAllowedException("Upload does not belong to the knowledge base");
        }
        Optional<KbaseEntity> kbase = kbaseRestService.findByUid(kbUid).filter(k -> !k.isDeleted());
        if (kbase.isEmpty()) {
            throw new ImageNotAllowedException("Knowledge base not found: " + kbUid);
        }
        String uploadOrg = upload.getOrgUid();
        String kbaseOrg = kbase.get().getOrgUid();
        if (StringUtils.hasText(uploadOrg) && StringUtils.hasText(kbaseOrg) && !uploadOrg.equals(kbaseOrg)) {
            throw new ImageNotAllowedException("Upload and knowledge base belong to different organizations");
        }
    }

    /** 对已加载资源做签名探测、上限校验并读出字节。包可见以便测试。 */
    AuthorizedImage read(Resource resource) throws IOException {
        byte[] data;
        try (InputStream in = resource.getInputStream()) {
            // 有界读取：最多 MAX_IMAGE_BYTES + 1 字节，用以判断是否超限，不信任 contentLength()
            data = in.readNBytes((int) MAX_IMAGE_BYTES + 1);
        }
        if (data.length == 0) {
            throw new ImageNotAllowedException("Image is empty");
        }
        if (data.length > MAX_IMAGE_BYTES) {
            throw new ImageNotAllowedException("Image exceeds " + MAX_IMAGE_BYTES + " bytes");
        }
        String detected = BdUploadUtils.detectSignatureMimeType(new ByteArrayInputStream(data));
        if (detected == null || !ALLOWED_MIME.contains(detected)) {
            throw new ImageNotAllowedException("Content is not a supported image");
        }
        MimeType mimeType = MimeTypeUtils.parseMimeType(detected);
        if (LOCALLY_DECODABLE.contains(detected)) {
            verifyDecodable(data);
        }
        String contentVersion = sha256Prefix(data) + ":" + data.length;
        return new AuthorizedImage(data, mimeType, contentVersion);
    }

    private void verifyDecodable(byte[] data) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(data))) {
            if (iis == null) {
                throw new ImageNotAllowedException("Image could not be decoded");
            }
            java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ImageNotAllowedException("Image signature does not match a decodable image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_IMAGE_PIXELS) {
                    throw new ImageNotAllowedException("Image pixel count exceeds " + MAX_IMAGE_PIXELS);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new ImageNotAllowedException("Image could not be decoded", e);
        }
    }

    private static String sha256Prefix(byte[] data) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            return java.util.HexFormat.of().formatHex(digest, 0, 12);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 读取被拒绝：资源不存在/不归属/不是支持的图片/超限。消息可安全返回给调用方，不含路径。 */
    public static class ImageNotAllowedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public ImageNotAllowedException(String message) {
            super(message);
        }

        public ImageNotAllowedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
