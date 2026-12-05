package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiKnowledgeUrlUtils;
import com.bytedesk.ai.provider.zhipuai.ZhipuaiZragUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ZhipuaiKnowledgeService {

    public record UploadFile(Resource resource, String filename) {
    }

    private final RestClient restClient;
    private final RestClient zragClient;
    private final String apiKey;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ZhipuaiKnowledgeService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl(baseUrl)).build();
        this.zragClient = builder.clone().baseUrl(ZhipuaiZragUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiKnowledgeResponse create(ZhipuaiKnowledgeRequest request) {
        validateKnowledge(request, true);
        requireAvailable();
        return parse(restClient.post().uri("knowledge").header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse list(Integer page, Integer size) {
        validatePagination(page, size);
        requireAvailable();
        return parse(restClient.get().uri(builder -> {
            var uri = builder.pathSegment("knowledge");
            if (page != null) {
                uri.queryParam("page", page);
            }
            if (size != null) {
                uri.queryParam("size", size);
            }
            return uri.build();
        }).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse detail(String id) {
        Assert.hasText(id, "knowledge id must not be blank");
        requireAvailable();
        return parse(restClient.get().uri("knowledge/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse update(String id, ZhipuaiKnowledgeRequest request) {
        Assert.hasText(id, "knowledge id must not be blank");
        validateKnowledge(request, false);
        requireAvailable();
        return parse(restClient.put().uri("knowledge/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse delete(String id) {
        Assert.hasText(id, "knowledge id must not be blank");
        requireAvailable();
        return parse(restClient.delete().uri("knowledge/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse capacity() {
        requireAvailable();
        return parse(restClient.get().uri("knowledge/capacity")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse retrieve(ZhipuaiKnowledgeRetrieveRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.query(), "query must not be blank");
        Assert.isTrue(request.query().codePointCount(0, request.query().length()) <= 1000,
                "query must not exceed 1000 characters");
        Assert.notEmpty(request.knowledgeIds(), "knowledge_ids must not be empty");
        Assert.isTrue(request.knowledgeIds().stream().allMatch(StringUtils::hasText),
                "knowledge_ids must not contain blank IDs");
        range(request.topK(), 1, 20, "top_k");
        range(request.topN(), 1, 100, "top_n");
        range(request.recallRatio(), 0, 100, "recall_ratio");
        range(request.rerankStatus(), 0, 1, "rerank_status");
        if (request.recallMethod() != null) {
            Assert.isTrue(Set.of("embedding", "keyword", "mixed").contains(request.recallMethod()),
                    "unsupported recall_method");
        }
        if (request.rerankModel() != null) {
            Assert.isTrue(Set.of("rerank", "rerank-pro").contains(request.rerankModel()), "unsupported rerank_model");
        }
        if (request.fractionalThreshold() != null) {
            Assert.isTrue(request.fractionalThreshold() >= 0 && request.fractionalThreshold() <= 1,
                    "fractional_threshold must be between 0 and 1");
        }
        requireAvailable();
        return parse(restClient.post().uri("knowledge/retrieve")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse listDocuments(String knowledgeId, Integer page, Integer size, String word) {
        Assert.hasText(knowledgeId, "knowledge_id must not be blank");
        validatePagination(page, size);
        requireAvailable();
        return parse(restClient.get().uri(builder -> {
            Map<String, Object> values = new HashMap<>();
            values.put("knowledgeId", knowledgeId);
            var uri = builder.pathSegment("document").queryParam("knowledge_id", "{knowledgeId}");
            if (page != null) {
                uri.queryParam("page", page);
            }
            if (size != null) {
                uri.queryParam("size", size);
            }
            if (word != null) {
                uri.queryParam("word", "{word}");
                values.put("word", word);
            }
            return uri.build(values);
        }).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse retrieveOmni(ZhipuaiKnowledgeOmniRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notEmpty(request.knows(), "knows must not be empty");
        for (var knowledge : request.knows()) {
            Assert.notNull(knowledge, "knows items must not be null");
            Assert.hasText(knowledge.id(), "knowledge id must not be blank");
        }
        Assert.isTrue(StringUtils.hasText(request.query())
                || (request.multimodalParts() != null && !request.multimodalParts().isEmpty()),
                "query or multimodal_parts is required");
        if (request.multimodalParts() != null) {
            for (var part : request.multimodalParts()) {
                Assert.notNull(part, "multimodal_parts items must not be null");
                Assert.isTrue("image_url".equals(part.type()), "unsupported multimodal part type");
                Assert.hasText(part.url(), "multimodal part url must not be blank");
            }
        }
        if (request.recallMethod() != null) {
            Assert.isTrue(Set.of("embedding", "keyword", "mixed").contains(request.recallMethod()),
                    "unsupported recall_method");
        }
        if (request.recallRatio() != null) {
            Assert.isTrue(request.recallRatio() >= 0 && request.recallRatio() <= 1,
                    "recall_ratio must be between 0 and 1");
        }
        if (request.topK() != null) {
            Assert.isTrue(request.topK() > 0, "top_k must be positive");
        }
        if (request.topN() != null) {
            Assert.isTrue(request.topN() > 0, "top_n must be positive");
        }
        requireAvailable();
        return parse(zragClient.post().uri("retrieval/retrieve")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse document(String id) {
        Assert.hasText(id, "document id must not be blank");
        requireAvailable();
        return parse(restClient.get().uri("document/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse deleteDocument(String id) {
        Assert.hasText(id, "document id must not be blank");
        requireAvailable();
        return parse(restClient.delete().uri("document/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse uploadUrls(ZhipuaiKnowledgeUrlUploadRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.knowledgeId(), "knowledge_id must not be blank");
        Assert.notEmpty(request.uploadDetail(), "upload_detail must not be empty");
        for (var item : request.uploadDetail()) {
            Assert.notNull(item, "upload_detail items must not be null");
            Assert.hasText(item.url(), "url must not be blank");
            Assert.notNull(item.knowledgeType(), "knowledge_type is required");
            Assert.isTrue(Set.of(1, 2, 3, 5, 6, 7).contains(item.knowledgeType()), "unsupported knowledge_type");
            range(item.sentenceSize(), 20, 2000, "sentence_size");
        }
        requireAvailable();
        return parse(restClient.post().uri("document/upload_url")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse uploadFiles(String knowledgeId, List<UploadFile> files,
            ZhipuaiKnowledgeUploadOptions options) {
        Assert.hasText(knowledgeId, "knowledge id must not be blank");
        Assert.notEmpty(files, "files must not be empty");
        Assert.notNull(options, "upload options must not be null");
        if (options.knowledgeType() != null) {
            Assert.isTrue(Set.of(1, 2, 3, 5, 6, 7).contains(options.knowledgeType()), "unsupported knowledge_type");
        }
        range(options.sentenceSize(), 20, 2000, "sentence_size");
        if (options.wordNumLimit() != null) {
            Assert.isTrue(options.wordNumLimit().matches("[0-9]+"), "word_num_limit must be numeric");
        }
        if (options.callbackHeader() != null) {
            try {
                var header = objectMapper.readTree(options.callbackHeader());
                Assert.isTrue(header != null && header.isObject(),
                        "callback_header must be a JSON object");
            } catch (IOException e) {
                throw new IllegalArgumentException("callback_header must be a JSON object", e);
            }
        }
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        for (UploadFile file : files) {
            Assert.notNull(file, "file must not be null");
            Assert.notNull(file.resource(), "file resource must not be null");
            Assert.hasText(file.filename(), "filename must not be blank");
            try {
                Assert.isTrue(file.resource().contentLength() > 0, "file must not be empty");
            } catch (IOException e) {
                throw new IllegalArgumentException("file is not readable", e);
            }
            body.part("files", file.resource(), MediaType.APPLICATION_OCTET_STREAM).filename(file.filename());
        }
        if (options.knowledgeType() != null) {
            body.part("knowledge_type", options.knowledgeType().toString());
        }
        if (options.customSeparator() != null) {
            options.customSeparator().forEach(separator -> {
                Assert.notNull(separator, "custom_separator must not contain null");
                body.part("custom_separator", separator);
            });
        }
        if (options.sentenceSize() != null) {
            body.part("sentence_size", options.sentenceSize().toString());
        }
        if (options.parseImage() != null) {
            body.part("parse_image", options.parseImage().toString());
        }
        if (options.callbackUrl() != null) {
            body.part("callback_url", options.callbackUrl());
        }
        if (options.callbackHeader() != null) {
            body.part("callback_header", options.callbackHeader(), MediaType.APPLICATION_JSON);
        }
        if (options.wordNumLimit() != null) {
            body.part("word_num_limit", options.wordNumLimit());
        }
        if (options.reqId() != null) {
            body.part("req_id", options.reqId());
        }
        requireAvailable();
        return parse(restClient.post().uri("document/upload_document/{id}", knowledgeId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body.build()).retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse reembed(String id, ZhipuaiKnowledgeCallbackRequest request) {
        Assert.hasText(id, "document id must not be blank");
        requireAvailable();
        var call = restClient.post().uri("document/embedding/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        if (request != null) {
            call.contentType(MediaType.APPLICATION_JSON).body(request);
        }
        return parse(call.retrieve().body(String.class));
    }

    public ZhipuaiKnowledgeResponse documentImages(String id) {
        Assert.hasText(id, "document id must not be blank");
        requireAvailable();
        return parse(restClient.post().uri("document/slice/image_list/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(String.class));
    }

    private static void validateKnowledge(ZhipuaiKnowledgeRequest request, boolean create) {
        Assert.notNull(request, "request must not be null");
        if (create) {
            Assert.notNull(request.embeddingId(), "embedding_id is required");
            Assert.hasText(request.name(), "name must not be blank");
        } else if (request.name() != null) {
            Assert.hasText(request.name(), "name must not be blank");
        }
        if (request.embeddingId() != null) {
            Assert.isTrue(Set.of(3, 11, 12).contains(request.embeddingId()), "unsupported embedding_id");
        }
        if (request.embeddingModel() != null) {
            Assert.isTrue(Set.of("Embedding-2", "Embedding-3", "Embedding-3-pro").contains(request.embeddingModel()),
                    "unsupported embedding_model");
        }
        range(request.contextual(), 0, 1, "contextual");
    }

    private static void validatePagination(Integer page, Integer size) {
        if (page != null) {
            Assert.isTrue(page > 0, "page must be positive");
        }
        if (size != null) {
            Assert.isTrue(size > 0, "size must be positive");
        }
    }

    private static void range(Integer value, int min, int max, String field) {
        if (value != null) {
            Assert.isTrue(value >= min && value <= max, field + " is out of range");
        }
    }

    private ZhipuaiKnowledgeResponse parse(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new IllegalStateException("Zhipuai knowledge returned an empty response");
        }
        final ZhipuaiKnowledgeResponse response;
        try {
            response = objectMapper.readValue(raw, ZhipuaiKnowledgeResponse.class);
        } catch (IOException e) {
            throw new IllegalStateException("Invalid Zhipuai knowledge response", e);
        }
        if (response == null || response.code() == null) {
            throw new IllegalStateException("Zhipuai knowledge response has no code");
        }
        if (response.code() != 200) {
            throw new IllegalStateException("Zhipuai knowledge request failed: "
                    + response.code() + " " + response.message());
        }
        return response;
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }
}
