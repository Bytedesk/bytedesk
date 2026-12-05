/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.realtime;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 百炼 Realtime 配置（规划 §4.6）：{@code spring.ai.aliyun.realtime.*}。
 *
 * <p>默认全部关闭；WS 桥接需 {@code enabled=true} 且显式配置 {@code allowedOrigins}（空 = 拒绝所有浏览器 Origin），
 * 以及显式 {@code allowedModels}（空 = 拒绝所有模型）。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.aliyun.realtime")
public class AliyunRealtimeProperties {

    /** 是否注册 WS 桥接 Handler（默认关闭）。 */
    private boolean enabled = false;

    /** 本地 WS 桥接路径。 */
    private String path = "/ws/aliyun/realtime";

    /** 浏览器 Origin 精确白名单（不含通配符）；空 = 拒绝所有浏览器握手。 */
    private List<String> allowedOrigins = new ArrayList<>();

    /** 显式覆盖上游 WS 地址（含占位符 {workspaceId}）；为空时按 provider baseUrl 推导。 */
    private String wsUrl;

    /** 显式覆盖上游 WebRTC / AOQ 地址（含占位符 {workspaceId}）。 */
    private String webrtcUrl;

    /** 显式 workspace id；baseUrl 已含 workspace 时可省。 */
    private String workspaceId;

    /** 每用户最大并发 WS 连接数。 */
    private int maxConcurrentPerUser = 4;

    /** 每实例最大并发 WS 连接总数。 */
    private int maxConcurrentTotal = 200;

    /** 单连接空闲超时（秒），0 = 不限制。 */
    private long idleTimeoutSeconds = 300;

    /** 单连接绝对最长时长（秒），0 = 不限制。 */
    private long maxSessionDurationSeconds = 3600;

    /** 单帧 / 分片重组消息最大字节数。 */
    private long maxMessageBytes = 1L * 1024 * 1024;

    /** 每方向待发送队列最大字节数（背压阈值）。 */
    private long maxQueueBytes = 4L * 1024 * 1024;

    /** 握手票据有效期（秒）。 */
    private long ticketTtlSeconds = 60;

    /** 票据签发速率：每用户每分钟最大次数。 */
    private int ticketMaxPerMinutePerUser = 30;

    /** AOQ 凭证申请速率：每用户每分钟最大次数。 */
    private int aoqMaxPerMinutePerUser = 30;

    /** 可选 X-DashScope-DataInspection 头：enable | disable，为空不发送。 */
    private String dataInspection;

    /** 允许通过桥接访问的模型（空 = 拒绝所有，必须显式配置）。 */
    private List<String> allowedModels = new ArrayList<>();
}
