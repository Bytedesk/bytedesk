/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.file;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.AbstractArkApiService;
import com.bytedesk.ai.provider.volcengine.ArkServiceFactory;
import com.bytedesk.ai.provider.volcengine.file.ArkFileObject.Deleted;
import com.bytedesk.ai.provider.volcengine.file.ArkFileObject.FilePage;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import com.volcengine.ark.runtime.models.file.FileDeleted;
import com.volcengine.ark.runtime.models.file.FileListResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 Files API 服务：上传 / 查询详情 / 列表 / 删除
 *
 * <p>基于官方 SDK（{@code com.volcengine:ark-runtime}）的
 * {@code POST /api/v3/files}（multipart）、{@code GET|DELETE /api/v3/files/{id}}、{@code GET /api/v3/files}。</p>
 *
 * <p>两种上传方式：本地文件（multipart {@code file}）或公网 URL（multipart {@code url}），二者互斥。</p>
 *
 * <ul>
 * <li>上传：https://console.volcengine.com/ark/region:cn-beijing/docs/upload-files-api</li>
 * <li>Files API 概述：https://console.volcengine.com/ark/region:cn-beijing/docs/file-api</li>
 * </ul>
 */
@Slf4j
@Service
public class ArkFileService extends AbstractArkApiService {

    /** purpose 取值 */
    public static final String PURPOSE_USER_DATA = "user_data";
    public static final String PURPOSE_AGENT = "agent";
    public static final String PURPOSE_VOICE = "voice";

    private static final Set<String> PURPOSES = Set.of(PURPOSE_USER_DATA, PURPOSE_AGENT, PURPOSE_VOICE);

    /** 音色注册模型（purpose=voice 时顶层 model 必填，当前官方仅支持此模型） */
    public static final String VOICE_MODEL = "doubao-seed-audio-1-5-261128";

    private static final double MIN_FPS = 0.2;

    private static final double MAX_FPS = 5.0;

    /** 补齐 SDK 缺失的顶层 model part 的上传接口，见 {@link ArkFileApi} */
    private final ArkFileApi fileApi;

    public ArkFileService(
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        super(baseUrl, apiKey);
        this.fileApi = ArkServiceFactory.createApi(ArkFileApi.class, this.apiKey != null ? this.apiKey : "",
                this.baseUrl, ArkServiceFactory.platformObjectMapper());
    }

    /**
     * 上传本地文件（multipart）。
     *
     * @param content      文件内容
     * @param filename     文件名
     * @param contentType  MIME 类型（可为空，按文件名推断 octet-stream）
     * @param purpose      用途：user_data / agent / voice
     * @param expireAt     过期时间（Unix 秒）；voice 可传 -1 表示永久
     * @param videoFps     视频抽帧频率（仅视频文件，可为空）
     * @return 文件对象（status 通常为 processing，轮询直至 active）
     */
    public ArkFileObject upload(byte[] content, String filename, String contentType, String purpose, Long expireAt,
            Double videoFps) {
        return upload(new UploadCommand().setContent(content).setFilename(filename).setContentType(contentType)
                .setPurpose(purpose).setExpireAt(expireAt).setVideoFps(videoFps));
    }

    /** 便捷重载：上传 user_data 用途的本地文件。 */
    public ArkFileObject upload(byte[] content, String filename, String contentType) {
        return upload(content, filename, contentType, PURPOSE_USER_DATA, null, null);
    }

    /**
     * 上传音色注册文件（{@code purpose=voice}），使用默认音色注册模型 {@link #VOICE_MODEL}。
     *
     * @param content  音频文件内容（仅支持本地文件，服务端限制单文件不超过 15 MB）
     * @param filename 文件名
     * @param expireAt 过期时间（Unix 秒）；{@code -1} 表示永久有效，{@code null} 使用服务端默认
     */
    public ArkFileObject uploadVoice(byte[] content, String filename, Long expireAt) {
        return upload(new UploadCommand().setContent(content).setFilename(filename)
                .setPurpose(PURPOSE_VOICE).setExpireAt(expireAt));
    }

    /**
     * 通过公网 URL 上传（服务端拉取）。
     *
     * @param url      公网 URL（http/https；tos:// 仅非 voice 用途支持）
     * @param purpose  用途
     * @param expireAt 过期时间（Unix 秒），可为空
     */
    public ArkFileObject uploadByUrl(String url, String purpose, Long expireAt) {
        return upload(new UploadCommand().setUrl(url).setPurpose(purpose).setExpireAt(expireAt));
    }

    /**
     * 统一上传入口：{@code content} 与 {@code url} 二选一。
     */
    public ArkFileObject upload(UploadCommand command) {
        requireAvailable();
        validate(command);

        MultipartBody.Part filePart = null;
        RequestBody urlBody = null;
        if (command.getContent() != null) {
            String name = StringUtils.hasText(command.getFilename()) ? command.getFilename() : "file";
            String type = StringUtils.hasText(command.getContentType()) ? command.getContentType()
                    : "application/octet-stream";
            filePart = MultipartBody.Part.createFormData("file", name,
                    RequestBody.create(command.getContent(), MediaType.parse(type)));
        } else {
            urlBody = RequestBody.create(command.getUrl(), MediaType.parse("text/plain"));
        }
        RequestBody purposeBody = RequestBody.create(command.getPurpose(), MediaType.parse("text/plain"));
        // 顶层 model 仅 purpose=voice 允许/必填，其他用途传入会被服务端拒绝（HTTP 400）
        RequestBody voiceModelBody = PURPOSE_VOICE.equals(command.getPurpose())
                ? RequestBody.create(StringUtils.hasText(command.getModel()) ? command.getModel() : VOICE_MODEL,
                        MediaType.parse("text/plain"))
                : null;
        RequestBody expireBody = command.getExpireAt() != null
                ? RequestBody.create(String.valueOf(command.getExpireAt()), MediaType.parse("text/plain")) : null;
        RequestBody fpsBody = command.getVideoFps() != null
                ? RequestBody.create(String.valueOf(command.getVideoFps()), MediaType.parse("text/plain")) : null;
        RequestBody modelBody = StringUtils.hasText(command.getVideoModel())
                ? RequestBody.create(command.getVideoModel(), MediaType.parse("text/plain")) : null;
        RequestBody bucketBody = StringUtils.hasText(command.getTosBucket())
                ? RequestBody.create(command.getTosBucket(), MediaType.parse("text/plain")) : null;
        RequestBody prefixBody = StringUtils.hasText(command.getTosPrefix())
                ? RequestBody.create(command.getTosPrefix(), MediaType.parse("text/plain")) : null;

        com.volcengine.ark.runtime.models.file.FileObject file = ArkServiceFactory.execute(
                fileApi.uploadFile(filePart, purposeBody, voiceModelBody, expireBody, urlBody, fpsBody, modelBody, bucketBody,
                        prefixBody, headers(null)));
        log.debug("Volcengine file uploaded: id={}, purpose={}, status={}", file.getId(), file.getPurpose(),
                file.getStatus() != null ? file.getStatus().getValue() : null);
        return toFile(file);
    }

    /** 查询文件详情（可轮询直至 status=active）。 */
    public ArkFileObject retrieve(String fileId) {
        Assert.hasText(fileId, "fileId must not be blank");
        requireAvailable();
        return toFile(ArkServiceFactory.execute(arkApi.retrieveFile(fileId, headers(null))));
    }

    /**
     * 分页查询文件列表。
     *
     * @param limit   单页数量，可为空（服务端默认）
     * @param after   上一页 last_id 游标
     * @param purpose 按用途过滤
     * @param order   asc / desc
     */
    public FilePage list(Integer limit, String after, String purpose, String order) {
        return list(limit, after, purpose, order, null);
    }

    /**
     * 分页查询文件列表（可按 TOS 存储范围过滤）。
     *
     * @param scopeId 存储范围 id（上传到自有 TOS 时使用），可为空
     */
    public FilePage list(Integer limit, String after, String purpose, String order, String scopeId) {
        requireAvailable();
        if (StringUtils.hasText(purpose)) {
            Assert.isTrue(PURPOSES.contains(purpose), "purpose must be one of " + PURPOSES + " but was " + purpose);
        }
        if (StringUtils.hasText(order)) {
            Assert.isTrue("asc".equals(order) || "desc".equals(order), "order must be asc or desc but was " + order);
        }
        FileListResponse page = StringUtils.hasText(scopeId)
                ? ArkServiceFactory.execute(arkApi.listFiles(limit, after, purpose, order, scopeId, headers(null)))
                : ArkServiceFactory.execute(arkApi.listFiles(limit, after, purpose, order, headers(null)));
        FilePage result = new FilePage();
        // SDK 单值枚举无法承载官方 "list" 值（已由 platformObjectMapper 放宽），此处按官方规范固定
        result.setObject("list");
        result.setFirstId(page.getFirstId());
        result.setLastId(page.getLastId());
        result.setHasMore(page.getHasMore());
        result.setData(page.getData() == null ? java.util.List.of()
                : page.getData().stream().map(ArkFileService::toFile).toList());
        return result;
    }

    /** 删除文件。 */
    public Deleted delete(String fileId) {
        Assert.hasText(fileId, "fileId must not be blank");
        requireAvailable();
        FileDeleted deleted = ArkServiceFactory.execute(arkApi.deleteFile(fileId, headers(null)));
        Deleted result = new Deleted();
        result.setObject(deleted.getObject() != null ? deleted.getObject().getValue() : "file");
        result.setId(deleted.getId());
        result.setDeleted(deleted.getDeleted());
        return result;
    }

    /**
     * 阻塞轮询直至文件变为 active（或 failed / 超时）。
     *
     * @param fileId        文件 id
     * @param timeoutMillis 最长等待毫秒
     * @param intervalMillis 轮询间隔毫秒
     * @return active 的文件对象
     * @throws IllegalStateException 超时或处理失败
     */
    public ArkFileObject waitUntilActive(String fileId, long timeoutMillis, long intervalMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (true) {
            ArkFileObject file = retrieve(fileId);
            if (file.isActive()) {
                return file;
            }
            if ("failed".equals(file.getStatus())) {
                throw new IllegalStateException("Volcengine file " + fileId + " processing failed: "
                        + (file.getError() != null ? file.getError().getCode() + " " + file.getError().getMessage() : ""));
            }
            if (System.currentTimeMillis() >= deadline) {
                throw new IllegalStateException("Timed out waiting for volcengine file " + fileId + " to become active");
            }
            try {
                Thread.sleep(intervalMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for volcengine file " + fileId, e);
            }
        }
    }

    // =====================================================================================
    // 校验 / 映射
    // =====================================================================================

    static void validate(UploadCommand c) {
        Assert.notNull(c, "upload command must not be null");
        boolean hasContent = c.getContent() != null && c.getContent().length > 0;
        boolean hasUrl = StringUtils.hasText(c.getUrl());
        Assert.isTrue(hasContent || hasUrl, "either content or url is required");
        Assert.isTrue(!(hasContent && hasUrl), "content and url are mutually exclusive");
        Assert.hasText(c.getPurpose(), "purpose is required");
        Assert.isTrue(PURPOSES.contains(c.getPurpose()), "purpose must be one of " + PURPOSES + " but was " + c.getPurpose());
        if (PURPOSE_VOICE.equals(c.getPurpose())) {
            Assert.isTrue(hasContent, "purpose=voice requires a local file (url upload is not supported)");
            Assert.isNull(c.getTosBucket(), "purpose=voice does not support tos storage");
            Assert.isNull(c.getVideoFps(), "purpose=voice does not support preprocess_configs");
            Assert.isNull(c.getVideoModel(), "purpose=voice does not support preprocess_configs");
        } else {
            Assert.isTrue(!StringUtils.hasText(c.getModel()),
                    "model is only supported when purpose=" + PURPOSE_VOICE + " (server rejects it with HTTP 400)");
        }
        if (c.getVideoFps() != null) {
            Assert.isTrue(c.getVideoFps() >= MIN_FPS && c.getVideoFps() <= MAX_FPS,
                    "preprocess_configs.video.fps must be in [" + MIN_FPS + ", " + MAX_FPS + "] but was " + c.getVideoFps());
        }
        if (hasUrl) {
            String url = c.getUrl();
            Assert.isTrue(url.startsWith("http://") || url.startsWith("https://") || url.startsWith("tos://"),
                    "url must start with http://, https:// or tos:// but was " + url);
            Assert.isTrue(PURPOSE_VOICE.equals(c.getPurpose()) || !url.startsWith("tos://"),
                    "tos:// url is not supported when purpose=voice");
        }
    }

    static ArkFileObject toFile(com.volcengine.ark.runtime.models.file.FileObject f) {
        Assert.notNull(f, "file must not be null");
        ArkFileObject o = new ArkFileObject();
        o.setObject(f.getObject() != null ? f.getObject().getValue() : "file");
        o.setId(f.getId());
        o.setPurpose(f.getPurpose() != null ? f.getPurpose().getValue() : null);
        o.setModel(f.getModel());
        o.setDescription(f.getDescription());
        o.setFilename(f.getFilename());
        o.setBytes(f.getBytes());
        o.setMimeType(f.getMimeType());
        o.setCreatedAt(f.getCreatedAt());
        o.setExpireAt(f.getExpireAt());
        o.setStatus(f.getStatus() != null ? f.getStatus().getValue() : null);
        o.setDownloadUrl(f.getDownloadUrl());
        com.volcengine.ark.runtime.models.file.TosLocation tos = f.getTos();
        if (tos != null) {
            ArkFileObject.TosLocation tosLocation = new ArkFileObject.TosLocation();
            tosLocation.setBucket(tos.getBucket());
            tosLocation.setObjectKey(tos.getObjectKey());
            o.setTos(tosLocation);
        }
        com.volcengine.ark.runtime.models.file.PreprocessConfigs preprocessConfigs = f.getPreprocessConfigs();
        if (preprocessConfigs != null) {
            com.volcengine.ark.runtime.models.file.Video video = preprocessConfigs.getVideo();
            if (video != null) {
                ArkFileObject.PreprocessConfigs pc = new ArkFileObject.PreprocessConfigs();
                ArkFileObject.Video v = new ArkFileObject.Video();
                v.setFps(video.getFps());
                v.setModel(video.getModel());
                pc.setVideo(v);
                o.setPreprocessConfigs(pc);
            }
        }
        com.volcengine.ark.runtime.models.file.FileError error = f.getError();
        if (error != null) {
            ArkFileObject.FileError e = new ArkFileObject.FileError();
            e.setCode(error.getCode());
            e.setMessage(error.getMessage());
            o.setError(e);
        }
        return o;
    }

    /**
     * 上传命令：{@code content} / {@code url} 二选一。
     */
    @lombok.Data
    public static class UploadCommand {

        private byte[] content;

        private String filename;

        private String contentType;

        private String url;

        /** user_data / agent / voice，必填 */
        private String purpose = PURPOSE_USER_DATA;

        /** 音色注册模型 ID / Endpoint ID（仅 purpose=voice；为空时使用 {@link #VOICE_MODEL}） */
        private String model;

        /** 过期时间（Unix 秒） */
        private Long expireAt;

        /** 视频抽帧频率 */
        private Double videoFps;

        /** 视频抽帧模型 */
        private String videoModel;

        /** 自有 TOS 桶 */
        private String tosBucket;

        /** 自有 TOS 前缀 */
        private String tosPrefix;

        public UploadCommand setContent(byte[] content) {
            this.content = content;
            return this;
        }

        public UploadCommand setFilename(String filename) {
            this.filename = filename;
            return this;
        }

        public UploadCommand setContentType(String contentType) {
            this.contentType = contentType;
            return this;
        }

        public UploadCommand setUrl(String url) {
            this.url = url;
            return this;
        }

        public UploadCommand setPurpose(String purpose) {
            this.purpose = purpose;
            return this;
        }

        public UploadCommand setModel(String model) {
            this.model = model;
            return this;
        }

        public UploadCommand setExpireAt(Long expireAt) {
            this.expireAt = expireAt;
            return this;
        }

        public UploadCommand setVideoFps(Double videoFps) {
            this.videoFps = videoFps;
            return this;
        }

        public UploadCommand setVideoModel(String videoModel) {
            this.videoModel = videoModel;
            return this;
        }

        public UploadCommand setTosBucket(String tosBucket) {
            this.tosBucket = tosBucket;
            return this;
        }

        public UploadCommand setTosPrefix(String tosPrefix) {
            this.tosPrefix = tosPrefix;
            return this;
        }
    }
}
