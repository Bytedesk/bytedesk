/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-07-12 10:36:12
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2024-12-07 10:43:27
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.starter.controller;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/flux")
@RequiredArgsConstructor
public class HelloFluxController {

    private final BytedeskProperties bytedeskProperties;

    private boolean isDebugDisabled() {
        return !Boolean.TRUE.equals(bytedeskProperties.getDebug());
    }

    // router中优先运行
    // http://127.0.0.1:9003/flux/
    @GetMapping({"", "/"})
    public ResponseEntity<?> index() {
        if (isDebugDisabled()) {
            return ResponseEntity.ok(JsonResult.error("Service is not available"));
        }
        return ResponseEntity.ok("Hello Bytedesk AI Flux");
    }

    // http://127.0.0.1:9003/flux/chat
    @Operation(
            summary = "流式获取回答",
            description = "以流的形式返回",
            responses = {
                @ApiResponse(responseCode = "200", description = "Get Stream Chat")
            })
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<?> getStreamAnswer() {
        if (isDebugDisabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        // 创建一个包含流数据的Flux
        Flux<String> flux = Flux.interval(Duration.ofMillis(100))
                .map(sequence -> "Data " + sequence)
                .take(50)
                .log();
        return ResponseEntity.ok(flux);
    }

    
}