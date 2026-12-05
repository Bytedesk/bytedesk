package com.bytedesk.core.utils;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * 出站请求 URL 安全校验（防 SSRF）：仅允许绝对 http(s) URL，且解析到的所有地址必须是公网地址。
 * 供网页抓取、IVR http 节点、工作流 http 节点等"由用户配置目标地址"的出站调用复用。
 */
public final class OutboundUrlPolicy {

    private OutboundUrlPolicy() {
    }

    /**
     * 校验 URL 形态：仅允许 http/https、禁止 userinfo、禁止 0 端口。
     *
     * @throws IllegalArgumentException URL 不合法时抛出
     */
    public static URI validateUrl(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("URL is required");
        }

        final URI uri;
        try {
            uri = new URI(value.trim());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL", e);
        }

        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null
                || !(scheme.toLowerCase(Locale.ROOT).equals("http")
                        || scheme.toLowerCase(Locale.ROOT).equals("https"))
                || host == null
                || uri.getRawUserInfo() != null
                || uri.getPort() == 0
                || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Only absolute HTTP(S) URLs without credentials are allowed");
        }

        return uri;
    }

    /**
     * 解析主机名并校验所有解析结果均为公网地址，防止 DNS 解析到内网/回环地址。
     *
     * @throws UnknownHostException 解析失败或命中非公网地址时抛出
     */
    public static InetAddress[] resolvePublicAddresses(String host) throws UnknownHostException {
        InetAddress[] addresses = InetAddress.getAllByName(host);
        if (addresses.length == 0) {
            throw new UnknownHostException("No address found");
        }
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new UnknownHostException("Non-public address resolution is blocked");
            }
        }
        return addresses;
    }

    /**
     * 校验 URL 形态并解析主机，任一解析结果为非公网地址即拒绝。
     *
     * @throws IllegalArgumentException URL 不合法时抛出
     * @throws UnknownHostException     解析失败或命中非公网地址时抛出
     */
    public static URI validatePublicUrl(String value) throws UnknownHostException {
        URI uri = validateUrl(value);
        resolvePublicAddresses(uri.getHost());
        return uri;
    }

    public static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }

        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = Byte.toUnsignedInt(bytes[0]);
            int second = Byte.toUnsignedInt(bytes[1]);
            int third = Byte.toUnsignedInt(bytes[2]);

            return first != 0
                    && first != 10
                    && first != 127
                    && first < 224
                    && !(first == 100 && second >= 64 && second <= 127)
                    && !(first == 169 && second == 254)
                    && !(first == 172 && second >= 16 && second <= 31)
                    && !(first == 192 && second == 0 && third == 0)
                    && !(first == 192 && second == 0 && third == 2)
                    && !(first == 192 && second == 88 && third == 99)
                    && !(first == 192 && second == 168)
                    && !(first == 198 && (second == 18 || second == 19))
                    && !(first == 198 && second == 51 && third == 100)
                    && !(first == 203 && second == 0 && third == 113);
        }

        if (address instanceof Inet6Address) {
            boolean globalUnicast = (bytes[0] & 0xE0) == 0x20;
            boolean protocolAssignment = bytes[0] == 0x20
                    && bytes[1] == 0x01
                    && (bytes[2] & 0xFE) == 0;
            boolean documentationRange = bytes[0] == 0x20
                    && bytes[1] == 0x01
                    && bytes[2] == 0x0D
                    && bytes[3] == (byte) 0xB8;
            boolean sixToFour = bytes[0] == 0x20 && bytes[1] == 0x02;
            return globalUnicast && !protocolAssignment && !documentationRange && !sixToFour;
        }

        return false;
    }
}
