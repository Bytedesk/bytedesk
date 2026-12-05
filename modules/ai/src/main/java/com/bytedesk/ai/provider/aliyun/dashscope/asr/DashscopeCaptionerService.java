/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 音频打标 Captioner（规划 N5）：与 Filetrans 同端点，{@code input.file_url} 单数；
 * 提交与查询共用 {@link DashscopeAsrFiletransService} 的 HTTP 逻辑和 {@link DashscopeAudioTaskOwnership}。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-captioner-http-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeCaptionerService {

    private final AliyunRestClientSupport support;

    private final DashscopeAsrFiletransService filetransService;

    private final DashscopeAudioTaskOwnership ownership;

    public DashscopeAudioTaskResponse submit(DashscopeCaptionerRequest request) {
        validate(request);
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
        DashscopeAudioTaskResponse response = filetransService.post(connection, request.toBody(), true);
        ownership.record(response.getTaskId(), connection.providerUid());
        return response;
    }

    public DashscopeAudioTaskResponse get(String taskId, String providerUid) {
        return filetransService.get(taskId, providerUid);
    }

    static void validate(DashscopeCaptionerRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getFileUrl())) {
            throw AliyunProviderException.invalid("fileUrl must not be blank");
        }
        if (request.getAudioSeparationEnabled() != null && !request.getAudioSeparationEnabled()
                && request.getAudioSeparationMaxSpk() != null) {
            throw AliyunProviderException.invalid("audioSeparationMaxSpk is only valid with audioSeparationEnabled=true");
        }
    }
}
