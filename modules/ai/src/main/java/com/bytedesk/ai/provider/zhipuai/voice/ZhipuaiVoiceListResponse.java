/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.voice;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 音色列表 响应
 * https://docs.bigmodel.cn/api-reference/模型-api/音色列表
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiVoiceListResponse {

    /** 音色列表 */
    @JsonProperty("voice_list")
    private List<Voice> voiceList;

    /**
     * 单个音色信息
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Voice {

        /** 音色 */
        private String voice;

        /** 音色名称 */
        @JsonProperty("voice_name")
        private String voiceName;

        /** 音色类型，OFFICIAL 为官方音色，PRIVATE 为自定义音色 */
        @JsonProperty("voice_type")
        private String voiceType;

        /** 试听音频的下载链接 */
        @JsonProperty("download_url")
        private String downloadUrl;

        /** 创建时间 */
        @JsonProperty("create_time")
        private String createTime;
    }
}
