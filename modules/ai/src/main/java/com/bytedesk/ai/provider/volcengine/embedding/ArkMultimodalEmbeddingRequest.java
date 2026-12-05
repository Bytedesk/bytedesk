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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 火山引擎方舟 多模态向量化 请求参数
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 *
 * <pre>
 * POST https://ark.cn-beijing.volces.com/api/v3/embeddings/multimodal
 * Authorization: Bearer {api-key}
 * </pre>
 *
 * <p>支持文本、图片、视频及其不限数量的混合输入；稀疏向量仅支持纯文本输入。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ArkMultimodalEmbeddingRequest {

    /** 默认多模态向量化模型（支持稀疏 / 多向量 / instructions / 自定义抽帧） */
    public static final String DEFAULT_MODEL = "doubao-embedding-vision-251215";

    /** 支持 {@code instructions} 字段的最低模型版本 */
    public static final String INSTRUCTIONS_MIN_MODEL_VERSION = "doubao-embedding-vision-251215";

    /** 稠密向量输出格式：float 数组（当前仅支持 float） */
    public static final String ENCODING_FORMAT_FLOAT = "float";

    /** 自定义视频抽帧：fps 取值下限 */
    public static final double FPS_MIN = 0.2;
    /** 自定义视频抽帧：fps 取值上限 */
    public static final double FPS_MAX = 5.0;
    /** 自定义视频抽帧：整段视频最多送入模型的 token 数下限 */
    public static final int MAX_VIDEO_TOKENS_MIN = 10240;
    /** 自定义视频抽帧：整段视频最多送入模型的 token 数上限 */
    public static final int MAX_VIDEO_TOKENS_MAX = 204800;
    /** 自定义视频抽帧：单帧最少 token 数下限 */
    public static final int MIN_FRAME_TOKENS_MIN = 16;
    /** 自定义视频抽帧：单帧最少 token 数上限 */
    public static final int MIN_FRAME_TOKENS_MAX = 128;
    /** 自定义视频抽帧：单帧最多 token 数下限 */
    public static final int MAX_FRAME_TOKENS_MIN = 128;
    /** 自定义视频抽帧：单帧最多 token 数上限 */
    public static final int MAX_FRAME_TOKENS_MAX = 640;
    /** 自定义视频抽帧：整段视频最少抽帧数下限 */
    public static final int MIN_FRAMES_MIN = 5;
    /** 自定义视频抽帧：整段视频最少抽帧数上限 */
    public static final int MIN_FRAMES_MAX = 16;

    /** 要调用的模型编码，默认 {@link #DEFAULT_MODEL} */
    private String model = DEFAULT_MODEL;

    /**
     * 指令字段，直接决定模型推理效果，需按业务场景定制（推荐），请勿直接使用系统默认值。
     * 仅 doubao-embedding-vision-251215 及后续版本支持。
     */
    private String instructions;

    /** 输入内容数组：文本 / 图片 / 视频，支持不限数量混合 */
    private List<InputItem> input;

    /** 稠密向量输出维度；稀疏向量固定维度不受影响，多向量子向量列数与其保持一致 */
    private Integer dimensions;

    /** 输出格式，当前仅支持 {@code float} */
    @JsonProperty("encoding_format")
    private String encodingFormat = ENCODING_FORMAT_FLOAT;

    /** 稀疏向量开关（仅纯文本输入，250615 及后续版本支持） */
    @JsonProperty("sparse_embedding")
    private SparseEmbedding sparseEmbedding;

    /** 多向量开关（251215 及后续版本支持） */
    @JsonProperty("multi_embedding")
    private MultiEmbedding multiEmbedding;

    /**
     * 输入项：{@code type=text} / {@code image_url} / {@code video_url} 三选一。
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class InputItem {

        /** 输入类型：{@code text} / {@code image_url} / {@code video_url} */
        private String type;

        /** 文本内容（type=text 时必填） */
        private String text;

        /** 图片 URL（type=image_url 时必填） */
        @JsonProperty("image_url")
        private ImageUrl imageUrl;

        /** 视频 URL（type=video_url 时必填） */
        @JsonProperty("video_url")
        private VideoUrl videoUrl;

        /** 构造纯文本输入项 */
        public static InputItem ofText(String text) {
            InputItem item = new InputItem();
            item.setType("text");
            item.setText(text);
            return item;
        }

        /** 构造图片 URL 输入项 */
        public static InputItem ofImageUrl(String url) {
            ImageUrl imageUrl = new ImageUrl();
            imageUrl.setUrl(url);
            InputItem item = new InputItem();
            item.setType("image_url");
            item.setImageUrl(imageUrl);
            return item;
        }

        /** 构造视频 URL 输入项（使用模型默认抽帧策略） */
        public static InputItem ofVideoUrl(String url) {
            VideoUrl videoUrl = new VideoUrl();
            videoUrl.setUrl(url);
            InputItem item = new InputItem();
            item.setType("video_url");
            item.setVideoUrl(videoUrl);
            return item;
        }
    }

    /**
     * 图片 URL（可访问的 URL 或图片 Base64 编码）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ImageUrl {

        /** 图片地址或 Base64 编码 */
        private String url;
    }

    /**
     * 视频 URL 及自定义抽帧参数（仅 251215 及后续版本支持，均可选）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class VideoUrl {

        /** 视频地址（mp4 / avi / mov，单视频 &lt; 50MB） */
        private String url;

        /** 抽帧频率（帧/秒），取值 [0.2, 5] */
        private Double fps;

        /** 整段视频最多送入模型的 token 数，取值 [10240, 204800] */
        @JsonProperty("max_video_tokens")
        private Integer maxVideoTokens;

        /** 单帧最少 token 数，取值 [16, 128] */
        @JsonProperty("min_frame_tokens")
        private Integer minFrameTokens;

        /** 单帧最多 token 数，取值 [128, 640] 且 &gt;= min_frame_tokens */
        @JsonProperty("max_frame_tokens")
        private Integer maxFrameTokens;

        /** 整段视频最少抽帧数，取值 [5, 16] */
        @JsonProperty("min_frames")
        private Integer minFrames;
    }

    /**
     * 稀疏向量开关。{@code type} 默认 disabled，设置为 enabled 开启。
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class SparseEmbedding {

        /** enabled / disabled */
        private String type;

        /** 开启稀疏向量 */
        public static SparseEmbedding enabled() {
            SparseEmbedding embedding = new SparseEmbedding();
            embedding.setType("enabled");
            return embedding;
        }
    }

    /**
     * 多向量开关。{@code type} 默认 disabled，设置为 enabled 开启。
     *
     * <p>不允许传空对象 {@code {}}；传入 {@code compression} 时返回压缩并 Base64 编码后的字符串，
     * 客户端需依次 Base64 解码、按压缩算法解压、按 fp16（2 字节小端序）解析，
     * 再按 [num_tokens, dimensions] 重塑为二维数组。</p>
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class MultiEmbedding {

        /** enabled / disabled */
        private String type;

        /** 压缩算法：blosc2 / zstd；不传则返回 float[][] */
        private String compression;

        /** 开启多向量（不压缩，返回 float[][]） */
        public static MultiEmbedding enabled() {
            MultiEmbedding embedding = new MultiEmbedding();
            embedding.setType("enabled");
            return embedding;
        }

        /** 开启多向量并指定压缩算法 */
        public static MultiEmbedding enabled(String compression) {
            MultiEmbedding embedding = enabled();
            embedding.setCompression(compression);
            return embedding;
        }
    }
}
