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

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟 多模态理解（图片 / 视频 / 文档 / 音频）请求参数
 *
 * <p>四个理解场景共用方舟 Responses API（{@code POST /api/v3/responses}），
 * 区别仅在于 content 项的类型与字段：</p>
 * <pre>
 * 图片  {@code {"type":"input_image",  "image_url" | "file_id", "detail"?}}
 * 视频  {@code {"type":"input_video",  "video_url" | "file_id", "fps"?}}
 * 文档  {@code {"type":"input_file",   "file_data" | "file_url" | "file_id", "filename"?}}
 * 音频  {@code {"type":"input_audio",  "audio_url" | "file_id"}}
 * </pre>
 *
 * <p>四种输入源均支持：Files API 上传后的 {@code file_id}（推荐，最大 512 MB）、
 * Base64 data URL（{@code data:{mime};base64,{data}}，图片 &lt; 10 MB / 视频文档 &lt; 50 MB / 音频 &lt; 25 MB，
 * 请求体 &lt; 64 MB）、公网 URL（图片 &lt; 10 MB / 视频 &lt; 50 MB / 音频 &lt; 25 MB）。</p>
 *
 * <ul>
 * <li>图片理解：https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding</li>
 * <li>视频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding</li>
 * <li>文档理解：https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding</li>
 * <li>音频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark multimodal understanding request (image / video / document / audio)")
public class ArkUnderstandingRequest {

    /** 默认视觉理解模型（方舟文档示例使用，支持图片 / 视频 / 文档） */
    public static final String DEFAULT_MODEL = "doubao-seed-2-1-pro-260915";

    /** 图片 detail 参数取值 */
    public static final String DETAIL_AUTO = "auto";
    public static final String DETAIL_LOW = "low";
    public static final String DETAIL_HIGH = "high";
    public static final String DETAIL_XHIGH = "xhigh";

    /** 模型编码或接入点 ID（ep-xxx），默认 {@link #DEFAULT_MODEL} */
    @Builder.Default
    private String model = DEFAULT_MODEL;

    /** 用户提问 / 指令，与媒体内容一起作为 user 消息发送 */
    private String prompt;

    /** 系统指令（Responses API {@code instructions} 字段），可选 */
    private String instructions;

    /** 最大输出 token 数，可选 */
    @JsonProperty("max_output_tokens")
    private Long maxOutputTokens;

    /** 采样温度，可选 */
    private Double temperature;

    /** Top-P，可选 */
    @JsonProperty("top_p")
    private Double topP;

    /**
     * 图片输入：公网 URL（&lt; 10 MB）、Base64 data URL（{@code data:image/png;base64,...}）或 Files API 的 file_id。
     * 多张图片可传多个，支持混合不同来源。
     */
    private List<MediaInput> images;

    /** 视频输入：公网 URL（&lt; 50 MB）、Base64 data URL（{@code data:video/mp4;base64,...}）或 file_id */
    private List<MediaInput> videos;

    /** 文档输入（PDF）：公网 URL（&lt; 50 MB）、Base64 data URL（{@code data:application/pdf;base64,...}）或 file_id */
    private List<MediaInput> documents;

    /** 音频输入：公网 URL（&lt; 25 MB）、Base64 data URL（{@code data:audio/mpeg;base64,...}）或 file_id；单次请求总时长 &le; 120 分钟 */
    private List<MediaInput> audios;

    /**
     * 媒体输入：{@link #url} / {@link #fileId} 二选一。
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "A single media input; provide either url or fileId")
    public static class MediaInput {

        /** 公网 URL 或 Base64 data URL */
        private String url;

        /** Files API 上传后的文件 ID（推荐，支持最大 512 MB） */
        @JsonProperty("file_id")
        private String fileId;

        /** 仅图片：{@code auto} / {@code low} / {@code high} / {@code xhigh}，控制图片理解精细度 */
        private String detail;

        /** 仅视频：抽帧频率（帧/秒），可选 */
        private Double fps;

        /** 仅文档：Base64 传入时建议携带的文件名（如 demo.pdf） */
        private String filename;

        /** 构造 URL / data URL 输入 */
        public static MediaInput ofUrl(String url) {
            MediaInput input = new MediaInput();
            input.setUrl(url);
            return input;
        }

        /** 构造 file_id 输入 */
        public static MediaInput ofFileId(String fileId) {
            MediaInput input = new MediaInput();
            input.setFileId(fileId);
            return input;
        }

        /** 构造带 detail 的图片 URL 输入 */
        public static MediaInput ofImage(String url, String detail) {
            MediaInput input = ofUrl(url);
            input.setDetail(detail);
            return input;
        }

        /** 构造带抽帧频率的视频输入 */
        public static MediaInput ofVideo(String url, Double fps) {
            MediaInput input = ofUrl(url);
            input.setFps(fps);
            return input;
        }

        /** 构造带文件名的文档输入（Base64 时必填 filename） */
        public static MediaInput ofDocument(String url, String filename) {
            MediaInput input = ofUrl(url);
            input.setFilename(filename);
            return input;
        }
    }
}
