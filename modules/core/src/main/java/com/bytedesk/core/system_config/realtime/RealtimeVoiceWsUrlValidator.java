/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-23 15:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *  Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.system_config.realtime;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * 实时语音上游 WebSocket 地址校验。
 *
 * <p>配置的 endpoint 会收到 bearer API Key，因此不能只校验 scheme：
 * 必须是绝对 wss URI，无 user-info/query/fragment，host 精确命中服务端 allowlist
 * （{@link RealtimeVoiceConfigConsts#PROPERTY_ALLOWED_HOSTS}），端口为 443 或省略；
 * 不允许通配符或 IP 字面量。平台与组织保存、运行时建连均复用本类。</p>
 */
public final class RealtimeVoiceWsUrlValidator {

    private static final int DEFAULT_WSS_PORT = 443;

    private RealtimeVoiceWsUrlValidator() {
    }

    /**
     * 返回 null 表示合法；否则返回错误原因（不含 secret）。
     */
    public static String validate(String url, Set<String> allowedHosts) {
        if (!StringUtils.hasText(url) || !url.equals(url.trim())) {
            return "upstream url is blank or has surrounding whitespace";
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return "upstream url is not a valid URI";
        }
        if (!uri.isAbsolute()) {
            return "upstream url must be absolute";
        }
        if (!"wss".equalsIgnoreCase(uri.getScheme())) {
            return "upstream url scheme must be wss";
        }
        if (uri.getRawUserInfo() != null) {
            return "upstream url must not contain user-info";
        }
        if (uri.getRawQuery() != null) {
            return "upstream url must not contain a query string";
        }
        if (uri.getRawFragment() != null) {
            return "upstream url must not contain a fragment";
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            return "upstream url host is missing";
        }
        int port = uri.getPort();
        if (port != -1 && port != DEFAULT_WSS_PORT) {
            return "upstream url port must be 443 or omitted";
        }
        if (host.matches("^[0-9.]+$") || host.contains("*")) {
            return "upstream url host must be an exact hostname, not an IP literal or wildcard";
        }
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            return "no allowed upstream hosts configured";
        }
        if (!allowedHosts.contains(host.toLowerCase())) {
            return "upstream host is not in the allowed host list";
        }
        return null;
    }

    /**
     * 读取 allowlist：属性缺省时仅允许官方 host。属性值为逗号分隔的精确 host，忽略空白并转小写。
     */
    public static Set<String> resolveAllowedHosts(Environment environment) {
        String raw = environment == null ? "" : environment.getProperty(RealtimeVoiceConfigConsts.PROPERTY_ALLOWED_HOSTS, "");
        Set<String> hosts = new LinkedHashSet<>();
        if (StringUtils.hasText(raw)) {
            Arrays.stream(raw.split(","))
                    .map(host -> host.trim())
                    .filter(StringUtils::hasText)
                    .map(host -> host.toLowerCase())
                    .forEach(hosts::add);
        }
        if (hosts.isEmpty()) {
            hosts.add(RealtimeVoiceConfigConsts.DEFAULT_ALLOWED_HOST);
        }
        return hosts;
    }
}
