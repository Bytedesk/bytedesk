/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.tts;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 文本转语音 响应
 * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
 *
 * <p>
 * 同步模式（stream=false）直接返回音频二进制（wav / pcm），不是 JSON，因此不使用本类；
 * 本类仅描述流式模式（stream=true）的每个 SSE data 帧，结构为 chat-completion 风格：
 * </p>
 * <pre>
 * data: {"id":"...","created":1752579443,"model":"glm-tts",
 *        "choices":[{"index":0,"delta":{"role":"assistant","return_sample_rate":24000,"content":"&lt;base64 pcm&gt;"}}]}
 * data: {"choices":[{"finish_reason":"stop","index":2}],"created":...,"id":"...","model":"glm-tts"}
 * </pre>
 * <p>
 * 上游以 {@code finish_reason=stop} 帧结束，<b>不发送</b> {@code [DONE]} 标记。
 * 出错时帧为 {@code {"error":{"code":"1214","message":"音色id不存在"}}}。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiTtsResponse {

    /** 流式结束原因 */
    public static final String FINISH_REASON_STOP = "stop";

    /** 官方推荐的采样率（Hz），播放 pcm 时应按此采样率 */
    public static final int RECOMMENDED_SAMPLE_RATE = 24000;

    /** 请求 ID */
    private String id;

    /** 请求创建时间，秒级 Unix 时间戳 */
    private Long created;

    /** 模型名称 */
    private String model;

    /** 流式音频分片列表 */
    private List<Choice> choices;

    /** 出错时的错误信息（正常帧中为 null） */
    private ErrorResponse error;

    /** 是否为结束帧（{@code finish_reason=stop}） */
    public boolean isFinish() {
        if (choices == null || choices.isEmpty()) {
            return false;
        }
        for (Choice choice : choices) {
            if (choice != null && FINISH_REASON_STOP.equals(choice.getFinishReason())) {
                return true;
            }
        }
        return false;
    }

    /** 是否为携带音频增量的帧 */
    public boolean isAudioDelta() {
        if (choices == null || choices.isEmpty()) {
            return false;
        }
        Choice choice = choices.get(0);
        return choice != null && choice.getDelta() != null && choice.getDelta().getContent() != null;
    }

    /** 便捷读取第一个分片的音频内容（base64 / hex 编码的 pcm 片段），无音频时返回 null */
    public String getAudioContent() {
        if (!isAudioDelta()) {
            return null;
        }
        return choices.get(0).getDelta().getContent();
    }

    /** 便捷读取第一个分片的采样率（Hz），无音频时返回 null */
    public Integer getSampleRate() {
        if (!isAudioDelta()) {
            return null;
        }
        return choices.get(0).getDelta().getReturnSampleRate();
    }

    /** 流式分片 */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Choice {

        /** 分片序号，从 0 开始递增 */
        private Integer index;

        /** 音频增量 */
        private Delta delta;

        /** 结束原因：{@code stop} 表示合成完成；非结束帧中为 null */
        @JsonProperty("finish_reason")
        private String finishReason;
    }

    /** 音频增量内容 */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Delta {

        /** 角色，固定 {@code assistant} */
        private String role;

        /** 返回音频的采样率（Hz），官方建议 24000 */
        @JsonProperty("return_sample_rate")
        private Integer returnSampleRate;

        /** 音频片段，按 {@code encode_format} 编码（base64 / hex）的 pcm 字节 */
        private String content;
    }

    /** 错误信息 */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ErrorResponse {

        /** 错误码，如 {@code 1214} */
        private String code;

        /** 错误描述 */
        private String message;
    }
}
