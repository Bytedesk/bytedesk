package com.bytedesk.ai.provider.zhipuai.realtime;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 智谱 Realtime WebSocket 桥接配置。
 *
 * <p>
 * 浏览器无法给 WebSocket 握手加 {@code Authorization} 头（官方文档明确说明），因此由后端做桥接：
 * 前端连本地 {@code /ws/zhipuai/realtime}，后端用 JDK {@code HttpClient} 连
 * {@code wss://open.bigmodel.cn/api/paas/v4/realtime} 并注入 API Key。桥接默认<b>关闭</b>，
 * 需显式开启；且仍受 {@code bytedesk.debug=true} 门禁。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.zhipuai.realtime")
public class ZhipuaiRealtimeProperties {

    /** 是否启用桥接端点（默认关闭） */
    private boolean enabled = false;

    /** 本地桥接路径 */
    private String path = "/ws/zhipuai/realtime";

    /**
     * 上游 WebSocket 地址；为空时按 {@code spring.ai.zhipuai.base-url} 把 http(s) 换成 ws(s)
     * 并拼接 {@code /api/paas/v4/realtime} 推导
     */
    private String baseUrl = "";
}
