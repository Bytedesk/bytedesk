/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.kbase.image;

import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.VectorSpaceId;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsEntity;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsKbaseVectorStoreResolver;
import com.bytedesk.kbase.config.KbaseConst;
import com.bytedesk.kbase.kbase.KbaseEntity;
import com.bytedesk.kbase.kbase.KbaseRestService;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.AuthorizedImage;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.ImageNotAllowedException;
import com.bytedesk.kbase.llm_file.image.FileImageVectorEntity;
import com.bytedesk.kbase.llm_file.image.FileImageVectorService;
import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRestService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 图片向量写入（规划 §4.3 / §5.1）：认领任务 → 读授权图片 → 上游生成向量 → {@code upsert} → 回查确认 → 标记成功。
 *
 * <p>向量与展示文本分离：{@link Document} 的 text 只是文件名，<b>不冒充图片描述</b>，仅供结果展示与引用；
 * 真正的向量由 {@link MultimodalEmbeddingModel#embedImage} 预计算后经 {@code upsert(EmbeddedDocument)} 写入，
 * 不经过 store 的 {@code add()} 路径（ES 的 add 要求重新 embed 文本）。文档 ID 稳定（{@code image_<uploadUid>_<spaceTagHash>}），
 * 更新走幂等 upsert，不先删旧文档。只有回查命中目标索引才 {@code markSuccess}；任一环节失败均 {@code markError}
 * 且原因脱敏（不含存储路径或凭据）。</p>
 *
 * <p>本服务不做「当前是否已激活多模态」的判断：调用方（上传事件监听 / 候选索引构建器）负责选择向量空间，
 * 本服务只校验配置与任务的 {@code spaceTag} 一致，防止把向量写进错误索引。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KbaseImageVectorIndexService {

    /** 与文本 chunk 的 {@code chunk_} 命名空间隔离。 */
    public static final String DOC_ID_PREFIX = "image_";

    /** 向量检索侧按数据源类型过滤的取值；与 {@code sourceType=CHUNK} 等并列。 */
    public static final String SOURCE_TYPE_IMAGE = "IMAGE";

    private final FileImageVectorService taskService;

    private final AuthorizedImageReader imageReader;

    private final MultimodalEmbeddingModelFactory modelFactory;

    private final EmbeddingSettingsKbaseVectorStoreResolver storeResolver;

    private final KbaseRestService kbaseRestService;

    private final UploadRestService uploadRestService;

    /** 单条任务的处理结果。 */
    public enum Outcome {
        /** 本次调用完成向量化并确认写入 */
        INDEXED,
        /** 任务不存在、已删除或已被其他 worker 认领/完成 */
        SKIPPED,
        /** 失败，已记录脱敏原因，可重试 */
        FAILED
    }

    /**
     * 处理一条任务。调用方必须传入与任务 {@code spaceTag} 同一向量空间的 MULTIMODAL 配置。
     */
    public Outcome index(String taskUid, EmbeddingSettingsEntity settings) {
        var claimed = taskService.claimForProcessing(taskUid);
        if (claimed.isEmpty()) {
            return Outcome.SKIPPED;
        }
        FileImageVectorEntity task = claimed.get();
        try {
            MultimodalEmbeddingModel model = modelFactory.create(settings);
            VectorSpaceId space = requireMatchingSpace(task, settings, model);
            if (model.vectorSpaceId().dimensions() != space.dimensions()) {
                throw new IllegalStateException("Embedding model dimensions do not match the task");
            }

            AuthorizedImage image = imageReader.read(task.getUploadUid(), task.getKbUid());
            task.setContentVersion(image.contentVersion());
            task.setMimeType(image.mimeType().toString());

            float[] vector = model.embedImage(new MultimodalEmbeddingModel.ImageInput(image.mimeType(), image.data()));

            Document document = buildDocument(task, image, space);
            VectorStore store = storeResolver.buildMultimodalVectorStore(settings, model);
            store.upsert(List.of(new EmbeddedDocument(document, vector)));

            // 回查确认：只有在目标索引中能按预计算向量命中目标 ID 才算成功。
            // 必须走 similaritySearch(float[])：不支持按 query embedding 检索的 store 会抛
            // UnsupportedOperationException，在此被记为失败，不降级为文本检索。
            SearchRequest probe = SearchRequest.builder()
                    .query("")
                    .topK(1)
                    .similarityThreshold(0.0)
                    .filterExpression(new FilterExpressionBuilder().eq("docId", document.getId()).build())
                    .build();
            List<Document> hits = store.similaritySearch(vector, probe);
            boolean confirmed = hits.stream().anyMatch(d -> document.getId().equals(d.getId()));
            if (!confirmed) {
                throw new IllegalStateException("Written vector was not found in the target index");
            }

            if (!taskService.markSuccess(task.getUid(), document.getId(), vector.length,
                    image.contentVersion(), image.mimeType().toString())) {
                store.delete(List.of(document.getId()));
                return Outcome.SKIPPED;
            }
            return Outcome.INDEXED;
        } catch (RuntimeException e) {
            taskService.markError(task.getUid(), sanitize(e));
            return Outcome.FAILED;
        }
    }

    public void deleteVectors(String uploadUid, String kbUid, EmbeddingSettingsEntity settings) {
        if (settings == null || !Boolean.TRUE.equals(settings.getEnabled()) || settings.isDeleted()) {
            return;
        }
        MultimodalEmbeddingModel model = modelFactory.create(settings);
        String activeSpaceTag = spaceTag(model.vectorSpaceId());
        List<String> documentIds = taskService.findByUploadUidAndKbUid(uploadUid, kbUid).stream()
                .filter(task -> activeSpaceTag.equals(task.getSpaceTag()))
                // 不用 FileImageVectorEntity::getDocId：@NullMarked 下方法引用会触发 Null type safety 警告
                .map(task -> task.getDocId())
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (!documentIds.isEmpty()) {
            storeResolver.buildMultimodalVectorStore(settings, model).delete(documentIds);
        }
    }

    public void deleteVectorsForKb(String kbUid, EmbeddingSettingsEntity settings) {
        if (settings == null || !Boolean.TRUE.equals(settings.getEnabled()) || settings.isDeleted()) {
            return;
        }
        MultimodalEmbeddingModel model = modelFactory.create(settings);
        String activeSpaceTag = spaceTag(model.vectorSpaceId());
        List<String> documentIds = taskService.findByKbUid(kbUid).stream()
                .filter(task -> activeSpaceTag.equals(task.getSpaceTag()))
                .map(task -> task.getDocId())
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (!documentIds.isEmpty()) {
            storeResolver.buildMultimodalVectorStore(settings, model).delete(documentIds);
        }
    }

    private VectorSpaceId requireMatchingSpace(FileImageVectorEntity task, EmbeddingSettingsEntity settings,
            MultimodalEmbeddingModel model) {
        if (settings == null || settings.isDeleted() || !Boolean.TRUE.equals(settings.getEnabled())) {
            throw new IllegalStateException("Embedding settings are not enabled");
        }
        VectorSpaceId space = model.vectorSpaceId();
        String expected = spaceTag(space);
        if (!expected.equals(task.getSpaceTag())) {
            throw new IllegalStateException("Task belongs to a different vector space");
        }
        return space;
    }

    static String spaceTag(VectorSpaceId space) {
        return space.provider() + "|" + space.model() + "|" + space.dimensions() + "|" + space.spaceTag();
    }

    /** 文档 ID：同一图片在同一向量空间下稳定，替换文件（contentVersion 变化）仍覆盖同一 ID。 */
    static String docId(FileImageVectorEntity task, VectorSpaceId space) {
        String key = task.getUploadUid() + "|" + spaceTag(space);
        return DOC_ID_PREFIX + task.getUploadUid() + "_" + Integer.toUnsignedString(key.hashCode(), 16);
    }

    private Document buildDocument(FileImageVectorEntity task, AuthorizedImage image, VectorSpaceId space) {
        UploadEntity upload = uploadRestService.findByUid(task.getUploadUid()).orElse(null);
        KbaseEntity kbase = kbaseRestService.findByUid(task.getKbUid()).orElse(null);
        String docId = docId(task, space);
        String fileName = upload != null && StringUtils.hasText(upload.getFileName()) ? upload.getFileName() : docId;

        // 与文本 chunk 相同的元数据结构，便于复用租户/知识库/启用/语言过滤与来源回查
        Map<String, Object> metadata = new java.util.HashMap<>();
        metadata.put("uid", task.getUid());
        metadata.put("sourceUid", task.getUploadUid());
        metadata.put("name", fileName);
        metadata.put(KbaseConst.KBASE_KB_UID, task.getKbUid());
        metadata.put("categoryUid", upload != null && upload.getCategoryUid() != null ? upload.getCategoryUid() : "");
        metadata.put("orgUid", StringUtils.hasText(task.getOrgUid()) ? task.getOrgUid()
                : (upload != null ? upload.getOrgUid() : ""));
        metadata.put("enabled", Boolean.TRUE.toString());
        metadata.put("tags", "");
        metadata.put("type", SOURCE_TYPE_IMAGE);
        String language = kbase != null && StringUtils.hasText(kbase.getSourceLanguage())
                ? kbase.getSourceLanguage().trim().toUpperCase() : "";
        metadata.put("language", language);
        metadata.put("sourceLanguage", language);
        metadata.put("translated", Boolean.FALSE.toString());
        metadata.put("sourceType", SOURCE_TYPE_IMAGE);
        metadata.put("docId", docId);
        metadata.put("fileUid", StringUtils.hasText(task.getFileUid()) ? task.getFileUid() : "");
        metadata.put("fileName", fileName);
        // fileUrl 仅作展示/引用；图片读取以 AuthorizedImageReader 为准，不信任此值
        metadata.put("fileUrl", upload != null && upload.getFileUrl() != null ? upload.getFileUrl() : "");
        metadata.put("mimeType", image.mimeType().toString());
        metadata.put("spaceTag", spaceTag(space));
        metadata.put("contentVersion", image.contentVersion());

        // text 仅用于展示与引用，不代表图片内容
        return new Document(docId, fileName, metadata);
    }

    /** 失败原因脱敏：保留类别与可操作信息，不含存储路径、凭据或上游响应体。 */
    static String sanitize(RuntimeException e) {
        if (e instanceof ImageNotAllowedException image) {
            return image.getMessage();
        }
        if (e instanceof com.bytedesk.ai.embedding.MultimodalEmbeddingModel.InvalidVectorException invalid) {
            return invalid.getMessage();
        }
        String message = e.getMessage();
        if (message == null) {
            return "Indexing failed: " + e.getClass().getSimpleName();
        }
        if (message.matches(".*(Provider returned HTTP|Volcengine returned HTTP|DashScope).*")) {
            return message;
        }
        if (e instanceof IllegalStateException && StringUtils.hasText(message) && !message.contains("/")
                && message.length() <= 160) {
            return message;
        }
        return "Indexing failed: " + e.getClass().getSimpleName();
    }
}
