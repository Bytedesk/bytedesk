package com.bytedesk.ai.provider.zhipuai.batch;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;

@Service
public class ZhipuaiBatchService {

    private final RestClient restClient;
    private final String apiKey;

    public ZhipuaiBatchService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiBatch create(ZhipuaiBatchCreateRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.inputFileId(), "input_file_id must not be blank");
        String endpoint = request.endpoint() == null ? "/v4/chat/completions" : request.endpoint();
        Assert.isTrue("/v4/chat/completions".equals(endpoint), "unsupported batch endpoint");
        if (request.metadata() != null) {
            Assert.isTrue(request.metadata().size() <= 16, "metadata must have at most 16 entries");
            for (Map.Entry<String, String> entry : request.metadata().entrySet()) {
                Assert.hasText(entry.getKey(), "metadata keys must not be blank");
                Assert.isTrue(entry.getKey().length() <= 64 && entry.getValue() != null
                        && entry.getValue().length() <= 512, "invalid metadata key or value length");
            }
        }
        requireAvailable();
        return requireResponse(restClient.post().uri("batches").header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ZhipuaiBatchCreateRequest(request.inputFileId(), endpoint,
                        request.autoDeleteInputFile(), request.metadata()))
                .retrieve().body(ZhipuaiBatch.class));
    }

    public ZhipuaiBatch retrieve(String id) {
        Assert.hasText(id, "batch id must not be blank");
        requireAvailable();
        return requireResponse(restClient.get().uri("batches/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(ZhipuaiBatch.class));
    }

    public ZhipuaiBatchListResponse list(String after, Integer limit) {
        if (limit != null) {
            Assert.isTrue(limit > 0, "limit must be positive");
        }
        requireAvailable();
        return requireResponse(restClient.get().uri(builder -> {
            var uri = builder.pathSegment("batches");
            if (StringUtils.hasText(after)) {
                uri.queryParam("after", after);
            }
            if (limit != null) {
                uri.queryParam("limit", limit);
            }
            return uri.build();
        }).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(ZhipuaiBatchListResponse.class));
    }

    public ZhipuaiBatch cancel(String id) {
        Assert.hasText(id, "batch id must not be blank");
        requireAvailable();
        return requireResponse(restClient.post().uri("batches/{id}/cancel", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).retrieve().body(ZhipuaiBatch.class));
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }

    private static <T> T requireResponse(T response) {
        if (response == null) {
            throw new IllegalStateException("Zhipuai batch returned an empty response");
        }
        return response;
    }
}
