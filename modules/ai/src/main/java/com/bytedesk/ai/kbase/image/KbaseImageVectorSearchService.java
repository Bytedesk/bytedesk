package com.bytedesk.ai.kbase.image;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsEntity;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsKbaseVectorStoreResolver;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsRestService;
import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRestService;
import com.bytedesk.core.upload.UploadTypeEnum;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.kbase.config.KbaseConst;
import com.bytedesk.kbase.kbase.KbaseEntity;
import com.bytedesk.kbase.kbase.KbaseRestService;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader;
import com.bytedesk.kbase.llm_file.image.AuthorizedImageReader.AuthorizedImage;
import com.bytedesk.kbase.llm_file.image.FileImageVectorEntity;
import com.bytedesk.kbase.llm_file.image.FileImageVectorService;
import com.bytedesk.kbase.llm_file.image.ImageVectorStatusEnum;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class KbaseImageVectorSearchService {

    public static final String SOURCE_TYPE_IMAGE = KbaseImageVectorIndexService.SOURCE_TYPE_IMAGE;

    private static final int MAX_TOP_K = 50;

    private final EmbeddingSettingsRestService settingsService;

    private final MultimodalEmbeddingModelFactory modelFactory;

    private final EmbeddingSettingsKbaseVectorStoreResolver storeResolver;

    private final AuthorizedImageReader imageReader;

    private final UploadRestService uploadRestService;

    private final KbaseRestService kbaseRestService;

    private final FileImageVectorService taskService;

    private final AuthService authService;

    public List<ImageSearchResult> testSearchText(String query, String kbUid, int topK, String language) {
        requireSuperUser();
        return searchText(query, kbUid, null, topK, language);
    }

    public List<ImageSearchResult> testSearchImage(String uploadUid, String kbUid, int topK, String language) {
        requireSuperUser();
        return searchImage(uploadUid, kbUid, null, topK, language);
    }

    public List<ImageSearchResult> searchText(String query, String kbUid, String orgUid, int topK, String language) {
        if (!StringUtils.hasText(query) || !StringUtils.hasText(kbUid)) {
            return List.of();
        }
        EmbeddingSettingsEntity settings = settingsService.findActiveMultimodalSettings().orElse(null);
        if (settings == null) {
            return List.of();
        }
        MultimodalEmbeddingModel model = modelFactory.create(settings);
        return search(model.embed(query), settings, kbUid, orgUid, topK, language);
    }

    public List<ImageSearchResult> searchImage(String uploadUid, String kbUid, String orgUid, int topK,
            String language) {
        if (!StringUtils.hasText(uploadUid) || !StringUtils.hasText(kbUid)) {
            return List.of();
        }
        EmbeddingSettingsEntity settings = settingsService.findActiveMultimodalSettings().orElse(null);
        if (settings == null) {
            return List.of();
        }
        MultimodalEmbeddingModel model = modelFactory.create(settings);
        AuthorizedImage image = imageReader.read(uploadUid, kbUid);
        float[] vector = model.embedImage(new MultimodalEmbeddingModel.ImageInput(image.mimeType(), image.data()));
        return search(vector, settings, kbUid, orgUid, topK, language);
    }

    private List<ImageSearchResult> search(float[] vector, EmbeddingSettingsEntity settings,
            String kbUid, String orgUid, int topK, String language) {
        var model = modelFactory.create(settings);
        var store = storeResolver.buildMultimodalVectorStore(settings, model);
        FilterExpressionBuilder filters = new FilterExpressionBuilder();
        var expression = filters.and(filters.eq("enabled", "true"),
                filters.eq("sourceType", SOURCE_TYPE_IMAGE));
        expression = filters.and(expression, filters.eq(KbaseConst.KBASE_KB_UID, kbUid));
        if (StringUtils.hasText(orgUid)) {
            expression = filters.and(expression, filters.eq("orgUid", orgUid));
        }
        if (StringUtils.hasText(language)) {
            expression = filters.and(expression,
                    filters.eq("language", language.trim().toUpperCase()));
        }
        SearchRequest request = SearchRequest.builder()
                .query("")
                .filterExpression(expression.build())
                .topK(Math.max(1, Math.min(topK, MAX_TOP_K)))
                .similarityThreshold(0.0)
                .build();

        List<ImageSearchResult> results = new ArrayList<>();
        for (Document document : store.similaritySearch(vector, request)) {
            Map<String, Object> metadata = document.getMetadata();
            String uploadUid = metadataString(metadata, "sourceUid");
            String resultKbUid = metadataString(metadata, KbaseConst.KBASE_KB_UID);
            if (!StringUtils.hasText(uploadUid) || !kbUid.equals(resultKbUid)
                    || !isCurrentUploadAllowed(uploadUid, kbUid, orgUid)) {
                continue;
            }
            FileImageVectorEntity task = taskService.findByUploadUidAndKbUid(uploadUid, kbUid).stream()
                    .filter(item -> document.getId().equals(item.getDocId()))
                    .filter(item -> item.statusEnum() == ImageVectorStatusEnum.SUCCESS)
                    .findFirst().orElse(null);
            if (task == null || !task.getSpaceTag().equals(KbaseImageVectorIndexService.spaceTag(model.vectorSpaceId()))) {
                continue;
            }
            results.add(new ImageSearchResult(
                    uploadUid,
                    metadataString(metadata, "name"),
                    metadataString(metadata, "fileName"),
                    metadataString(metadata, "fileUrl"),
                    metadataString(metadata, "fileUid"),
                    metadataString(metadata, "language"),
                    document.getScore() != null ? document.getScore().doubleValue() : 0.0));
        }
        return results;
    }

    private boolean isCurrentUploadAllowed(String uploadUid, String kbUid, String orgUid) {
        UploadEntity upload = uploadRestService.findByUid(uploadUid)
                .filter(item -> !item.isDeleted())
                .filter(item -> UploadTypeEnum.LLM_FILE.name().equalsIgnoreCase(item.getType()))
                .filter(item -> kbUid.equals(item.getKbUid()))
                .orElse(null);
        if (upload == null || StringUtils.hasText(orgUid) && !orgUid.equals(upload.getOrgUid())) {
            return false;
        }
        KbaseEntity kbase = kbaseRestService.findByUid(kbUid).filter(item -> !item.isDeleted()).orElse(null);
        return kbase != null && (!StringUtils.hasText(orgUid) || orgUid.equals(kbase.getOrgUid()));
    }

    private static String metadataString(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        return value != null ? value.toString() : "";
    }

    private void requireSuperUser() {
        if (authService.getUser() == null || !authService.getUser().isSuperUser()) {
            throw new SecurityException("Only a superuser can test multimodal image search");
        }
    }

    public record ImageSearchResult(String uploadUid, String sourceName, String fileName, String fileUrl,
            String fileUid, String language, double score) {
    }
}
