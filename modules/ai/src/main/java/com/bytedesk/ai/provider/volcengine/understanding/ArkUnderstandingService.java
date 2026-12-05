/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.understanding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.ArkServiceFactory;
import com.bytedesk.ai.provider.volcengine.SpringAIVolcengineChatConfig;
import com.bytedesk.ai.provider.volcengine.understanding.ArkUnderstandingRequest.MediaInput;
import com.volcengine.ark.runtime.models.responses.ContentItemAudio;
import com.volcengine.ark.runtime.models.responses.ContentItemFile;
import com.volcengine.ark.runtime.models.responses.ContentItemImage;
import com.volcengine.ark.runtime.models.responses.ContentItemText;
import com.volcengine.ark.runtime.models.responses.ContentItemVideo;
import com.volcengine.ark.runtime.models.responses.ContentItemType;
import com.volcengine.ark.runtime.models.responses.ImageDetail;
import com.volcengine.ark.runtime.models.responses.ItemEasyMessage;
import com.volcengine.ark.runtime.models.responses.ItemOutputMessage;
import com.volcengine.ark.runtime.models.responses.MessageContent;
import com.volcengine.ark.runtime.models.responses.MessageRole;
import com.volcengine.ark.runtime.models.responses.OutputContentItem;
import com.volcengine.ark.runtime.models.responses.OutputContentItemReasoningText;
import com.volcengine.ark.runtime.models.responses.OutputContentItemText;
import com.volcengine.ark.runtime.models.responses.ResponsesInput;
import com.volcengine.ark.runtime.models.responses.ResponsesRequest;
import com.volcengine.ark.runtime.models.responses.Response;
import com.volcengine.ark.runtime.models.responses.ResponseStatus;
import com.volcengine.ark.runtime.models.responses.ResponseUsage;
import com.volcengine.ark.runtime.service.ArkApi;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 多模态理解 REST 服务（图片 / 视频 / 文档 / 音频）
 *
 * <p>基于方舟官方 SDK（{@code com.volcengine:ark-runtime}）的 Responses API
 * {@code POST /api/v3/responses}。Files API（{@code /api/v3/files}）见 {@code ArkFileService}。
 * 客户端经 {@link ArkServiceFactory} 构建（官方 {@code ArkService} 在本仓库 Jackson 2.21 下无法加载，
 * 见该类说明）。</p>
 *
 * <ul>
 * <li>图片理解：https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding</li>
 * <li>视频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding</li>
 * <li>文档理解：https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding</li>
 * <li>音频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding</li>
 * </ul>
 *
 * <p>api-key 复用 {@code spring.ai.volcengine.api-key}；base-url 复用 {@code spring.ai.volcengine.base-url}
 * （经 {@link SpringAIVolcengineChatConfig#normalizeBaseUrl} 去掉 /api/v3 后交给 SDK）。</p>
 */
@Slf4j
@Service
public class ArkUnderstandingService {

    private static final Set<String> IMAGE_DETAILS = Set.of(
            ArkUnderstandingRequest.DETAIL_AUTO,
            ArkUnderstandingRequest.DETAIL_LOW,
            ArkUnderstandingRequest.DETAIL_HIGH,
            ArkUnderstandingRequest.DETAIL_XHIGH);

    private final ArkApi arkApi;

    private final String apiKey;

    public ArkUnderstandingService(
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
        String resolvedBaseUrl = StringUtils.hasText(baseUrl)
                ? SpringAIVolcengineChatConfig.normalizeBaseUrl(baseUrl)
                : "https://ark.cn-beijing.volces.com";
        // 未配置 key 时仍构造（ArkApi 是惰性 Retrofit 代理），调用时再拒绝
        this.arkApi = ArkServiceFactory.createApi(this.apiKey != null ? this.apiKey : "", resolvedBaseUrl);
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    // =====================================================================================
    // 理解：统一入口 + 四个便捷重载
    // =====================================================================================

    /**
     * 多模态理解（图片 / 视频 / 文档 / 音频可任意混合）。
     *
     * @param request 理解请求（images / videos / documents / audios 至少一项）
     * @return 提炼后的理解结果（文本 + 思考过程 + token 用量）
     * @throws IllegalArgumentException 参数不满足约束
     * @throws IllegalStateException    未配置 API Key
     * @throws ArkHttpException         方舟接口调用失败（含 {@link ArkAPIError} 错误码）
     */
    public ArkUnderstandingResponse understand(ArkUnderstandingRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Volcengine api key is not configured");
        }

        ResponsesRequest responsesRequest = buildResponsesRequest(request);
        long start = System.currentTimeMillis();
        Response response = ArkServiceFactory.execute(
                arkApi.createResponse(responsesRequest, responsesRequest.getModel(), Map.of()));
        log.debug("Volcengine understanding completed: id={}, status={}, model={}, elapsed={}ms",
                response.getId(), response.getStatus(), response.getModel(), System.currentTimeMillis() - start);

        return toResponse(response);
    }

    /** 便捷重载：单张图片（URL / data URL）理解。 */
    public ArkUnderstandingResponse understandImage(String imageUrl, String prompt) {
        return understand(ArkUnderstandingRequest.builder()
                .prompt(prompt)
                .images(List.of(MediaInput.ofUrl(imageUrl)))
                .build());
    }

    /** 便捷重载：单个视频（URL / data URL）理解，可指定抽帧频率。 */
    public ArkUnderstandingResponse understandVideo(String videoUrl, Double fps, String prompt) {
        return understand(ArkUnderstandingRequest.builder()
                .prompt(prompt)
                .videos(List.of(MediaInput.ofVideo(videoUrl, fps)))
                .build());
    }

    /** 便捷重载：单个 PDF 文档（URL / data URL）理解，可指定文件名。 */
    public ArkUnderstandingResponse understandDocument(String fileUrl, String filename, String prompt) {
        return understand(ArkUnderstandingRequest.builder()
                .prompt(prompt)
                .documents(List.of(MediaInput.ofDocument(fileUrl, filename)))
                .build());
    }

    /** 便捷重载：单个音频（URL / data URL）理解。 */
    public ArkUnderstandingResponse understandAudio(String audioUrl, String prompt) {
        return understand(ArkUnderstandingRequest.builder()
                .prompt(prompt)
                .audios(List.of(MediaInput.ofUrl(audioUrl)))
                .build());
    }

    // =====================================================================================
    // 请求构建
    // =====================================================================================

    ResponsesRequest buildResponsesRequest(ArkUnderstandingRequest request) {
        List<com.volcengine.ark.runtime.models.responses.ContentItem> content = new ArrayList<>();
        appendText(content, request.getPrompt());

        if (request.getImages() != null) {
            for (MediaInput image : request.getImages()) {
                ContentItemImage.Builder builder = ContentItemImage.builder().type(ContentItemType.INPUT_IMAGE);
                if (StringUtils.hasText(image.getUrl())) {
                    builder.imageUrl(image.getUrl());
                } else {
                    builder.fileId(image.getFileId());
                }
                if (StringUtils.hasText(image.getDetail())) {
                    builder.detail(ImageDetail.fromValue(image.getDetail()));
                }
                content.add(builder.build());
            }
        }
        if (request.getVideos() != null) {
            for (MediaInput video : request.getVideos()) {
                ContentItemVideo.Builder builder = ContentItemVideo.builder().type(ContentItemType.INPUT_VIDEO);
                if (StringUtils.hasText(video.getUrl())) {
                    builder.videoUrl(video.getUrl());
                } else {
                    builder.fileId(video.getFileId());
                }
                if (video.getFps() != null) {
                    builder.fps(video.getFps());
                }
                content.add(builder.build());
            }
        }
        if (request.getDocuments() != null) {
            for (MediaInput document : request.getDocuments()) {
                ContentItemFile.Builder builder = ContentItemFile.builder().type(ContentItemType.INPUT_FILE);
                if (StringUtils.hasText(document.getUrl())) {
                    // data URL 走 file_data，公网 URL 走 file_url（与官方文档一致）
                    if (document.getUrl().startsWith("data:")) {
                        builder.fileData(document.getUrl());
                    } else {
                        builder.fileUrl(document.getUrl());
                    }
                } else {
                    builder.fileId(document.getFileId());
                }
                if (StringUtils.hasText(document.getFilename())) {
                    builder.filename(document.getFilename());
                }
                content.add(builder.build());
            }
        }
        if (request.getAudios() != null) {
            for (MediaInput audio : request.getAudios()) {
                ContentItemAudio.Builder builder = ContentItemAudio.builder().type(ContentItemType.INPUT_AUDIO);
                if (StringUtils.hasText(audio.getUrl())) {
                    builder.audioUrl(audio.getUrl());
                } else {
                    builder.fileId(audio.getFileId());
                }
                content.add(builder.build());
            }
        }

        ItemEasyMessage message = ItemEasyMessage.builder()
                .role(MessageRole.USER)
                .content(MessageContent.ofList(content))
                .build();

        ResponsesRequest.Builder builder = ResponsesRequest.builder()
                .model(request.getModel())
                .input(ResponsesInput.ofList(List.of(message)));
        if (StringUtils.hasText(request.getInstructions())) {
            builder.instructions(request.getInstructions());
        }
        if (request.getMaxOutputTokens() != null) {
            builder.maxOutputTokens(request.getMaxOutputTokens());
        }
        if (request.getTemperature() != null) {
            builder.temperature(request.getTemperature());
        }
        if (request.getTopP() != null) {
            builder.topP(request.getTopP());
        }
        return builder.build();
    }

    private static void appendText(List<com.volcengine.ark.runtime.models.responses.ContentItem> content, String text) {
        if (StringUtils.hasText(text)) {
            content.add(ContentItemText.builder().type(ContentItemType.INPUT_TEXT).text(text).build());
        }
    }

    // =====================================================================================
    // 响应提炼
    // =====================================================================================

    static ArkUnderstandingResponse toResponse(Response response) {
        Assert.notNull(response, "response must not be null");
        ArkUnderstandingResponse result = new ArkUnderstandingResponse();
        result.setId(response.getId());
        result.setModel(response.getModel());
        result.setStatus(statusValue(response.getStatus()));

        StringBuilder text = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        List<com.volcengine.ark.runtime.models.responses.OutputItem> output = response.getOutput();
        if (output != null) {
            for (var item : output) {
                if (!(item instanceof ItemOutputMessage message)) {
                    continue;
                }
                List<OutputContentItem> parts = message.getContent();
                if (parts == null) {
                    continue;
                }
                for (OutputContentItem part : parts) {
                    String partText = part instanceof OutputContentItemText t ? t.getText()
                            : part instanceof OutputContentItemReasoningText r ? r.getText() : null;
                    if (StringUtils.hasLength(partText)) {
                        if (part instanceof OutputContentItemReasoningText) {
                            reasoning.append(partText);
                        } else {
                            text.append(partText);
                        }
                    }
                }
            }
        }
        result.setText(text.toString());
        if (!reasoning.isEmpty()) {
            result.setReasoningContent(reasoning.toString());
        }
        result.setUsage(toUsage(response.getUsage()));
        return result;
    }

    private static ArkUnderstandingResponse.Usage toUsage(ResponseUsage usage) {
        if (usage == null) {
            return null;
        }
        ArkUnderstandingResponse.Usage u = new ArkUnderstandingResponse.Usage();
        u.setInputTokens(usage.getInputTokens());
        u.setOutputTokens(usage.getOutputTokens());
        u.setTotalTokens(usage.getTotalTokens());
        return u;
    }

    private static String statusValue(ResponseStatus status) {
        return status != null ? status.getValue() : null;
    }

    // =====================================================================================
    // 校验
    // =====================================================================================

    static void validate(ArkUnderstandingRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
        Assert.hasText(request.getPrompt(), "prompt must not be blank");

        boolean hasMedia = hasItems(request.getImages()) || hasItems(request.getVideos())
                || hasItems(request.getDocuments()) || hasItems(request.getAudios());
        Assert.isTrue(hasMedia, "at least one of images / videos / documents / audios is required");

        validateMedia(request.getImages(), "images");
        validateMedia(request.getVideos(), "videos");
        validateMedia(request.getDocuments(), "documents");
        validateMedia(request.getAudios(), "audios");

        if (request.getImages() != null) {
            for (MediaInput image : request.getImages()) {
                if (StringUtils.hasText(image.getDetail())) {
                    Assert.isTrue(IMAGE_DETAILS.contains(image.getDetail()),
                            "images.detail must be one of " + IMAGE_DETAILS + " but was " + image.getDetail());
                }
            }
        }
        if (request.getVideos() != null) {
            for (MediaInput video : request.getVideos()) {
                if (video.getFps() != null) {
                    Assert.isTrue(video.getFps() > 0, "videos.fps must be > 0");
                }
            }
        }
        if (request.getDocuments() != null) {
            for (MediaInput document : request.getDocuments()) {
                if (StringUtils.hasText(document.getUrl()) && document.getUrl().startsWith("data:")
                        && !StringUtils.hasText(document.getFilename())) {
                    Assert.hasText(document.getFilename(), "documents.filename is required for Base64 data URL input");
                }
            }
        }
        if (request.getMaxOutputTokens() != null) {
            Assert.isTrue(request.getMaxOutputTokens() > 0, "max_output_tokens must be > 0");
        }
    }

    private static boolean hasItems(List<MediaInput> list) {
        return list != null && !list.isEmpty();
    }

    private static void validateMedia(List<MediaInput> list, String field) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            MediaInput input = list.get(i);
            Assert.notNull(input, field + "[" + i + "] must not be null");
            Assert.isTrue(StringUtils.hasText(input.getUrl()) || StringUtils.hasText(input.getFileId()),
                    field + "[" + i + "] must provide either url or file_id");
        }
    }

}
