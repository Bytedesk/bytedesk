/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.embedding;

import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.volcengine.embedding.ArkMultimodalEmbeddingRequest.InputItem;
import com.bytedesk.ai.provider.volcengine.embedding.ArkMultimodalEmbeddingRequest.VideoUrl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 多模态向量化 REST 服务
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 *
 * <p>方舟官方 Java SDK（ark-runtime）尚未封装 {@code /embeddings/multimodal} 接口，
 * 因此直接通过 {@link RestClient} 调用：</p>
 * <pre>
 * POST {base-url}/embeddings/multimodal
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * base-url 复用 {@code spring.ai.volcengine.base-url}（经 {@link #normalizeBaseUrl} 规范化为
 * 以 {@code /api/v3/} 结尾）；api-key 优先取 {@code spring.ai.volcengine.embedding.api-key}，
 * 缺失时回退 {@code spring.ai.volcengine.api-key}，与 {@code SpringAIVolcengineEmbeddingConfig} 口径一致。
 * </p>
 */
@Slf4j
@Service
public class ArkEmbeddingService {

    /** 官方方舟 API 地址（含版本段与结尾斜杠） */
    public static final String DEFAULT_BASE_URL = "https://ark.cn-beijing.volces.com/api/v3/";

    /** 多模态向量化接口路径（相对于规范化后的 base-url） */
    static final String MULTIMODAL_EMBEDDINGS_PATH = "embeddings/multimodal";

    private static final String VERSION_SEGMENT = "/api/v3";

    private static final Set<String> INPUT_TYPES = Set.of("text", "image_url", "video_url");

    private static final Set<String> COMPRESSION_ALGORITHMS = Set.of("blosc2", "zstd");

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ArkEmbeddingService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.embedding.api-key:${spring.ai.volcengine.api-key:}}") String apiKey) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .baseUrl(normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * 调用方舟多模态向量化接口。
     *
     * @param request 向量化请求（input 必填）
     * @return 向量化结果（含稠密向量、可选稀疏 / 多向量、token 用量）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      方舟接口调用失败
     */
    public ArkMultimodalEmbeddingResponse embed(ArkMultimodalEmbeddingRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Volcengine api key is not configured");
        }

        // 自行用 Jackson 2 序列化，确保 @JsonInclude(NON_NULL) 生效：
        // 官方明确 multi_embedding 不允许传空对象 {}，null 字段必须被省略
        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize volcengine embedding request", e);
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.path(MULTIMODAL_EMBEDDINGS_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        try {
            ArkMultimodalEmbeddingResponse response = objectMapper.readValue(raw, ArkMultimodalEmbeddingResponse.class);
            log.debug("Volcengine multimodal embedding response: id={}, model={}, dimensions={}, totalTokens={}",
                    response.getId(),
                    response.getModel(),
                    response.getData() != null && response.getData().getEmbedding() != null
                            ? response.getData().getEmbedding().size() : null,
                    response.getUsage() != null ? response.getUsage().getTotalTokens() : null);
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Volcengine multimodal embedding response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Volcengine multimodal embedding response", e);
        }
    }

    /**
     * 便捷重载：对单段文本向量化，直接返回稠密向量。
     */
    public List<Double> embedText(String text) {
        return embedText(text, null);
    }

    /**
     * 便捷重载：对单段文本向量化（可指定 instructions），直接返回稠密向量。
     */
    public List<Double> embedText(String text, String instructions) {
        return denseVector(embed(buildTextRequest(text, instructions)));
    }

    /**
     * 便捷重载：对单张图片（URL 或 Base64）向量化，直接返回稠密向量。
     */
    public List<Double> embedImage(String url) {
        return embedImage(url, null);
    }

    /**
     * 便捷重载：对单张图片（URL 或 Base64）向量化（可指定 instructions），直接返回稠密向量。
     */
    public List<Double> embedImage(String url, String instructions) {
        ArkMultimodalEmbeddingRequest request = new ArkMultimodalEmbeddingRequest();
        request.setInput(List.of(InputItem.ofImageUrl(url)));
        request.setInstructions(instructions);
        return denseVector(embed(request));
    }

    /**
     * 便捷重载：对单个视频 URL 向量化（模型默认抽帧策略），直接返回稠密向量。
     */
    public List<Double> embedVideo(String url) {
        return embedVideo(url, null, null);
    }

    /**
     * 便捷重载：对单个视频 URL 向量化，可指定 instructions 与自定义抽帧参数，直接返回稠密向量。
     */
    public List<Double> embedVideo(String url, String instructions, VideoUrl videoUrl) {
        ArkMultimodalEmbeddingRequest request = new ArkMultimodalEmbeddingRequest();
        if (videoUrl == null) {
            request.setInput(List.of(InputItem.ofVideoUrl(url)));
        } else {
            videoUrl.setUrl(url);
            InputItem item = new InputItem();
            item.setType("video_url");
            item.setVideoUrl(videoUrl);
            request.setInput(List.of(item));
        }
        request.setInstructions(instructions);
        return denseVector(embed(request));
    }

    /**
     * 构造纯文本请求（可指定 instructions），便于调用方追加稀疏 / 多向量等开关后再调用 {@link #embed}。
     */
    public static ArkMultimodalEmbeddingRequest buildTextRequest(String text, String instructions) {
        ArkMultimodalEmbeddingRequest request = new ArkMultimodalEmbeddingRequest();
        request.setInput(List.of(InputItem.ofText(text)));
        request.setInstructions(instructions);
        return request;
    }

    private static List<Double> denseVector(ArkMultimodalEmbeddingResponse response) {
        Assert.notNull(response.getData(), "embedding data must not be null");
        Assert.notNull(response.getData().getEmbedding(), "embedding must not be null");
        return response.getData().getEmbedding();
    }

    /**
     * 按官方文档约束校验请求参数。
     * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
     */
    static void validate(ArkMultimodalEmbeddingRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");

        List<InputItem> input = request.getInput();
        Assert.notEmpty(input, "input must not be empty");
        boolean textOnly = true;
        for (int i = 0; i < input.size(); i++) {
            InputItem item = input.get(i);
            Assert.notNull(item, "input[" + i + "] must not be null");
            Assert.hasText(item.getType(), "input[" + i + "].type must not be blank");
            Assert.isTrue(INPUT_TYPES.contains(item.getType()),
                    "input[" + i + "].type must be one of " + INPUT_TYPES + " but was " + item.getType());
            switch (item.getType()) {
                case "text" -> {
                    Assert.hasText(item.getText(), "input[" + i + "].text must not be blank");
                }
                case "image_url" -> {
                    Assert.notNull(item.getImageUrl(), "input[" + i + "].image_url must not be null");
                    Assert.hasText(item.getImageUrl().getUrl(), "input[" + i + "].image_url.url must not be blank");
                    textOnly = false;
                }
                case "video_url" -> {
                    Assert.notNull(item.getVideoUrl(), "input[" + i + "].video_url must not be null");
                    Assert.hasText(item.getVideoUrl().getUrl(), "input[" + i + "].video_url.url must not be blank");
                    validateVideoUrl(item.getVideoUrl(), "input[" + i + "].video_url");
                    textOnly = false;
                }
                default -> {
                    // 上面已校验 type 合法性，此处不可达
                }
            }
        }

        if (StringUtils.hasText(request.getEncodingFormat())) {
            Assert.isTrue(ArkMultimodalEmbeddingRequest.ENCODING_FORMAT_FLOAT.equals(request.getEncodingFormat()),
                    "encoding_format only supports 'float' but was " + request.getEncodingFormat());
        }
        if (request.getDimensions() != null) {
            Assert.isTrue(request.getDimensions() > 0, "dimensions must be > 0");
        }

        // 稀疏向量：仅支持纯文本输入
        if (request.getSparseEmbedding() != null) {
            Assert.hasText(request.getSparseEmbedding().getType(),
                    "sparse_embedding must not be an empty object; set type to 'enabled' or 'disabled'");
            if ("enabled".equals(request.getSparseEmbedding().getType())) {
                Assert.isTrue(textOnly, "sparse_embedding only supports pure text input");
            }
        }

        // 多向量：不允许传空对象 {}
        if (request.getMultiEmbedding() != null) {
            Assert.hasText(request.getMultiEmbedding().getType(),
                    "multi_embedding must not be an empty object; set type to 'enabled' or 'disabled'");
            if (StringUtils.hasText(request.getMultiEmbedding().getCompression())) {
                Assert.isTrue(COMPRESSION_ALGORITHMS.contains(request.getMultiEmbedding().getCompression()),
                        "multi_embedding.compression must be one of " + COMPRESSION_ALGORITHMS
                                + " but was " + request.getMultiEmbedding().getCompression());
            }
        }
    }

    /**
     * 校验自定义视频抽帧参数取值范围（仅 doubao-embedding-vision-251215 及后续版本支持）。
     */
    private static void validateVideoUrl(VideoUrl videoUrl, String field) {
        if (videoUrl.getFps() != null) {
            Assert.isTrue(videoUrl.getFps() >= ArkMultimodalEmbeddingRequest.FPS_MIN
                    && videoUrl.getFps() <= ArkMultimodalEmbeddingRequest.FPS_MAX,
                    field + ".fps must be between " + ArkMultimodalEmbeddingRequest.FPS_MIN
                            + " and " + ArkMultimodalEmbeddingRequest.FPS_MAX);
        }
        if (videoUrl.getMaxVideoTokens() != null) {
            Assert.isTrue(videoUrl.getMaxVideoTokens() >= ArkMultimodalEmbeddingRequest.MAX_VIDEO_TOKENS_MIN
                    && videoUrl.getMaxVideoTokens() <= ArkMultimodalEmbeddingRequest.MAX_VIDEO_TOKENS_MAX,
                    field + ".max_video_tokens must be between " + ArkMultimodalEmbeddingRequest.MAX_VIDEO_TOKENS_MIN
                            + " and " + ArkMultimodalEmbeddingRequest.MAX_VIDEO_TOKENS_MAX);
        }
        if (videoUrl.getMinFrameTokens() != null) {
            Assert.isTrue(videoUrl.getMinFrameTokens() >= ArkMultimodalEmbeddingRequest.MIN_FRAME_TOKENS_MIN
                    && videoUrl.getMinFrameTokens() <= ArkMultimodalEmbeddingRequest.MIN_FRAME_TOKENS_MAX,
                    field + ".min_frame_tokens must be between " + ArkMultimodalEmbeddingRequest.MIN_FRAME_TOKENS_MIN
                            + " and " + ArkMultimodalEmbeddingRequest.MIN_FRAME_TOKENS_MAX);
        }
        if (videoUrl.getMaxFrameTokens() != null) {
            Assert.isTrue(videoUrl.getMaxFrameTokens() >= ArkMultimodalEmbeddingRequest.MAX_FRAME_TOKENS_MIN
                    && videoUrl.getMaxFrameTokens() <= ArkMultimodalEmbeddingRequest.MAX_FRAME_TOKENS_MAX,
                    field + ".max_frame_tokens must be between " + ArkMultimodalEmbeddingRequest.MAX_FRAME_TOKENS_MIN
                            + " and " + ArkMultimodalEmbeddingRequest.MAX_FRAME_TOKENS_MAX);
        }
        if (videoUrl.getMinFrameTokens() != null && videoUrl.getMaxFrameTokens() != null) {
            Assert.isTrue(videoUrl.getMaxFrameTokens() >= videoUrl.getMinFrameTokens(),
                    field + ".max_frame_tokens must be >= min_frame_tokens");
        }
        if (videoUrl.getMinFrames() != null) {
            Assert.isTrue(videoUrl.getMinFrames() >= ArkMultimodalEmbeddingRequest.MIN_FRAMES_MIN
                    && videoUrl.getMinFrames() <= ArkMultimodalEmbeddingRequest.MIN_FRAMES_MAX,
                    field + ".min_frames must be between " + ArkMultimodalEmbeddingRequest.MIN_FRAMES_MIN
                            + " and " + ArkMultimodalEmbeddingRequest.MIN_FRAMES_MAX);
        }
    }

    /**
     * 规范化方舟 baseUrl：保证包含 {@code /api/v3} 版本段并以 {@code /} 结尾。
     *
     * <p>与 {@code SpringAIVolcengineChatConfig#normalizeBaseUrl} 方向相反：那边交给 SDK 自动拼接 /api/v3，
     * 这里是直接 REST 调用，需要补齐版本段。兼容用户在后台填写的
     * {@code https://ark.cn-beijing.volces.com}（无版本段）或带 /api/v3 的两种写法。</p>
     *
     * @param baseUrl 原始 baseUrl，可为 null/空白（返回官方默认地址）
     * @return 形如 {@code https://ark.cn-beijing.volces.com/api/v3/} 的规范地址
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_BASE_URL;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.isEmpty()) {
            return DEFAULT_BASE_URL;
        }
        if (!url.endsWith(VERSION_SEGMENT)) {
            url = url + VERSION_SEGMENT;
        }
        return url + "/";
    }
}
