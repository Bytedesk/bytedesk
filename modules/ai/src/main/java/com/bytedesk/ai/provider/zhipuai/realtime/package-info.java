/**
 * 智谱 Realtime（GLM-Realtime）WebSocket 桥接。
 *
 * <p>
 * 官方 {@code wss://open.bigmodel.cn/api/paas/v4/realtime}，提供实时音视频对话与多模态交互。
 * 由于浏览器不能给 WebSocket 加 Header，由后端桥接并注入 API Key；桥接默认关闭
 * （{@code spring.ai.zhipuai.realtime.enabled=false}），开启后仍受 {@code bytedesk.debug=true} 门禁。
 * </p>
 *
 * <p>
 * 直连 JDK {@code HttpClient} WebSocket，不使用 z-ai-sdk。
 * </p>
 */
package com.bytedesk.ai.provider.zhipuai.realtime;
