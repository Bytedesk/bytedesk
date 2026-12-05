package com.bytedesk.ai.provider.zhipuai.file;

import java.io.IOException;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;

@Service
public class ZhipuaiFileService {

    private static final Set<String> UPLOAD_PURPOSES =
            Set.of("batch", "code-interpreter", "agent", "voice-clone-input", "user_data");
    private static final Set<String> LIST_PURPOSES = Set.of("batch", "code-interpreter", "agent");
    private final RestClient restClient;
    private final String apiKey;

    public ZhipuaiFileService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiFileObject upload(Resource file, String filename, String purpose) {
        Assert.notNull(file, "file must not be null");
        Assert.hasText(filename, "filename must not be blank");
        Assert.hasText(purpose, "purpose must not be blank");
        Assert.isTrue(UPLOAD_PURPOSES.contains(purpose), "unsupported file purpose");
        try {
            Assert.isTrue(file.contentLength() > 0, "file must not be empty");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        requireAvailable();
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("purpose", purpose);
        body.part("file", file, MediaType.APPLICATION_OCTET_STREAM).filename(filename);
        return requireResponse(restClient.post().uri("files")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body.build())
                .retrieve().body(ZhipuaiFileObject.class));
    }

    public ZhipuaiFileListResponse list(String purpose, Integer limit, String order, String after) {
        Assert.hasText(purpose, "purpose must not be blank");
        Assert.isTrue(LIST_PURPOSES.contains(purpose), "purpose must be batch, code-interpreter or agent");
        if (limit != null) {
            Assert.isTrue(limit >= 1 && limit <= 100, "limit must be between 1 and 100");
        }
        if (order != null) {
            Assert.isTrue("created_at".equals(order), "order must be created_at");
        }
        requireAvailable();
        return requireResponse(restClient.get().uri(builder -> {
            var uri = builder.pathSegment("files").queryParam("purpose", purpose);
            if (limit != null) {
                uri.queryParam("limit", limit);
            }
            if (order != null) {
                uri.queryParam("order", order);
            }
            if (StringUtils.hasText(after)) {
                uri.queryParam("after", after);
            }
            return uri.build();
        }).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(ZhipuaiFileListResponse.class));
    }

    public ResponseEntity<byte[]> download(String id) {
        Assert.hasText(id, "file id must not be blank");
        requireAvailable();
        ResponseEntity<byte[]> response = restClient.get().uri("files/{id}/content", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().toEntity(byte[].class);
        if (response.getBody() == null) {
            throw new IllegalStateException("Zhipuai file download returned an empty response");
        }
        return response;
    }

    public ZhipuaiFileDeleted delete(String id) {
        Assert.hasText(id, "file id must not be blank");
        requireAvailable();
        return requireResponse(restClient.delete().uri("files/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(ZhipuaiFileDeleted.class));
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }

    private static <T> T requireResponse(T response) {
        if (response == null) {
            throw new IllegalStateException("Zhipuai files returned an empty response");
        }
        return response;
    }
}
