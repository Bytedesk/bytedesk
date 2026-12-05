package com.bytedesk.ai.provider.zhipuai.moderation;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;

@Service
public class ZhipuaiModerationService {

    private static final Set<String> MEDIA_TYPES = Set.of("image_url", "video_url", "audio_url");
    private final RestClient restClient;
    private final String apiKey;

    public ZhipuaiModerationService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiModerationResponse moderateText(String text) {
        return moderate(new ZhipuaiModerationRequest("moderation", text));
    }

    public ZhipuaiModerationResponse moderateImage(String url) {
        Assert.hasText(url, "image_url.url must not be blank");
        return moderate(new ZhipuaiModerationRequest("moderation",
                Map.of("type", "image_url", "image_url", Map.of("url", url))));
    }

    public ZhipuaiModerationResponse moderate(ZhipuaiModerationRequest request) {
        Assert.notNull(request, "request must not be null");
        String model = request.model() == null ? "moderation" : request.model();
        Assert.isTrue("moderation".equals(model), "model must be moderation");
        validateInput(request.input());
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
        ZhipuaiModerationResponse response = restClient.post().uri("moderations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(new ZhipuaiModerationRequest(model, request.input()))
                .retrieve().body(ZhipuaiModerationResponse.class);
        if (response == null) {
            throw new IllegalStateException("Zhipuai moderation returned an empty response");
        }
        return response;
    }

    private static void validateInput(Object input) {
        if (input instanceof String text) {
            validateText(text);
        } else if (input instanceof Map<?, ?> part) {
            validatePart(part);
        } else if (input instanceof List<?> parts) {
            Assert.notEmpty(parts, "input must not be empty");
            for (Object part : parts) {
                Assert.isTrue(part instanceof Map<?, ?>, "input items must be objects");
                validatePart((Map<?, ?>) part);
            }
        } else {
            throw new IllegalArgumentException("input must be a string, object or array of objects");
        }
    }

    private static void validatePart(Map<?, ?> part) {
        Object type = part.get("type");
        if ("text".equals(type)) {
            Assert.isTrue(part.get("text") instanceof String, "text must be a string");
            validateText((String) part.get("text"));
        } else {
            Assert.isTrue(type instanceof String && MEDIA_TYPES.contains(type), "unsupported input type");
            Object media = part.get(type);
            Assert.isTrue(media instanceof Map<?, ?>, type + " must be an object");
            Object url = ((Map<?, ?>) media).get("url");
            Assert.isTrue(url instanceof String && StringUtils.hasText((String) url), type + ".url must not be blank");
        }
    }

    private static void validateText(String text) {
        Assert.hasText(text, "text must not be blank");
        Assert.isTrue(text.codePointCount(0, text.length()) <= 2000, "text must not exceed 2000 characters");
    }
}
