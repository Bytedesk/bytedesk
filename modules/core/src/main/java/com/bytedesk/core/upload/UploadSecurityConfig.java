/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-08-23 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-08-23 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

import java.util.Arrays;
import java.util.List;

import jakarta.annotation.PostConstruct;

/**
 * 文件上传安全配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "bytedesk.upload.security")
public class UploadSecurityConfig {

    /**
     * 最大文件大小（字节），默认10MB
     */
    private long maxFileSize = 10 * 1024 * 1024L;

    /**
     * 允许的文件扩展名白名单
     */
    private List<String> allowedExtensions = getDefaultAllowedExtensions();

    /**
     * 危险文件扩展名黑名单
     */
    private List<String> dangerousExtensions = getDefaultDangerousExtensions();

    /**
     * 允许的MIME类型
     */
    private List<String> allowedMimeTypes = getDefaultAllowedMimeTypes();

    /**
     * 是否启用 MIME 类型过滤校验（默认关闭：仅拦截危险后缀黑名单）
     */
    private boolean enableMimeTypeValidation = false;

    /**
     * 扩展名策略：strict（默认）仅放行 allowedExtensions；audit 先放行但记录将被严格策略拒绝的扩展名，
     * 用于上线前盘点实际使用格式，盘点完成后应切换为 strict，不应长期停留在 audit。
     */
    private ExtensionPolicyMode extensionPolicyMode = ExtensionPolicyMode.STRICT;

    /**
     * 主动内容扩展名：浏览器可直接渲染执行（HTML/SVG/脚本等），上传一律拒绝，
     * 历史文件在预览时强制以附件下载
     */
    private List<String> activeContentExtensions = getDefaultActiveContentExtensions();

    /**
     * 是否启用图片内容验证
     */
    private boolean enableImageValidation = false;

    /**
     * 是否启用文件名过滤
     */
    private boolean enableFileNameFilter = true;

    /**
     * 是否强制重命名文件
     */
    private boolean forceRename = true;

    /**
     * 文件名最大长度
     */
    private int maxFileNameLength = 255;

    /**
     * 是否记录上传日志
     */
    private boolean enableUploadLog = false;

    /**
     * 是否启用病毒扫描（预留接口）
     */
    private boolean enableVirusScan = false;

    /**
     * 初始化默认配置
     */
    @PostConstruct
    public void initDefaults() {
        // 如果配置文件中没有设置，则使用默认值
        if (allowedExtensions == null || allowedExtensions.isEmpty()) {
            allowedExtensions = getDefaultAllowedExtensions();
        }
        if (dangerousExtensions == null || dangerousExtensions.isEmpty()) {
            dangerousExtensions = getDefaultDangerousExtensions();
        }
        if (allowedMimeTypes == null || allowedMimeTypes.isEmpty()) {
            allowedMimeTypes = getDefaultAllowedMimeTypes();
        }
        if (activeContentExtensions == null || activeContentExtensions.isEmpty()) {
            activeContentExtensions = getDefaultActiveContentExtensions();
        }
    }

    /**
     * 默认主动内容扩展名列表：服务端可执行脚本与浏览器主动内容。
     * 普通数据文件（ini/yml/sql 等）不属于主动内容，由 allowedExtensions 决定是否放行。
     */
    public static List<String> getDefaultActiveContentExtensions() {
        return Arrays.asList(
            // Java 服务端脚本（含本次线上告警出现的 jspx/jspa）
            "jsp", "jspx", "jspa", "jhtml", "jspf",
            // PHP 及其变体
            "php", "php3", "php4", "php5", "php7", "phtml", "pht", "phar",
            // .NET / 经典 ASP
            "asp", "aspx", "asa", "asax", "ascx", "ashx", "asmx", "cer", "cdx",
            // ColdFusion / Perl / Python / Shell 等服务端脚本
            "cfm", "cfml", "cfc", "py", "rb", "pl", "cgi", "sh", "bash", "bat", "cmd",
            "ps1", "psm1", "vbs", "vbe", "wsf", "wsh", "hta",
            // Web 服务器配置文件
            "htaccess", "htpasswd", "shtml", "stm",
            // 浏览器主动内容
            "html", "htm", "xhtml", "svg", "svgz", "xml", "xsl", "xslt", "mht", "mhtml"
        );
    }

    /**
     * 规范化扩展名：去空白、转小写、去掉前导点
     */
    public static String normalizeExtension(String extension) {
        if (extension == null) {
            return "";
        }
        String ext = extension.trim().toLowerCase();
        while (ext.startsWith(".")) {
            ext = ext.substring(1);
        }
        return ext;
    }

    /**
     * 是否属于主动内容（浏览器可直接渲染/执行的格式）
     */
    public boolean isActiveContentExtension(String extension) {
        String ext = normalizeExtension(extension);
        return !ext.isEmpty() && activeContentExtensions.contains(ext);
    }

    /**
     * 检查文件扩展名是否被允许。
     * strict/audit 模式均以 allowedExtensions 为放行依据（默认拒绝），
     * dangerousExtensions 与主动内容扩展名作为显式拒绝的双保险；
     * audit 模式仅放行会被严格策略拒绝的扩展名并交由调用方记录审计。
     */
    public boolean isExtensionAllowed(String extension) {
        return isExtensionAllowed(extension, null);
    }

    /**
     * 检查文件扩展名是否被允许，并通过 auditRejected 告知调用方该扩展名在 strict 模式下会被拒绝
     * （仅 audit 模式且实际放行时置为 true）
     */
    public boolean isExtensionAllowed(String extension, boolean[] auditRejected) {
        String ext = normalizeExtension(extension);
        if (ext.isEmpty()) {
            return false;
        }
        // 显式拒绝优先：危险扩展名与主动内容永远不允许
        if (dangerousExtensions.contains(ext) || activeContentExtensions.contains(ext)) {
            return false;
        }
        boolean allowed = allowedExtensions.contains(ext);
        if (allowed) {
            return true;
        }
        // 未在白名单：strict 拒绝；audit 放行并标记，供调用方记录审计
        if (extensionPolicyMode == ExtensionPolicyMode.AUDIT) {
            if (auditRejected != null) {
                auditRejected[0] = true;
            }
            return true;
        }
        return false;
    }

    /**
     * 当前是否为审计模式（放行但记录）
     */
    public boolean isAuditMode() {
        return extensionPolicyMode == ExtensionPolicyMode.AUDIT;
    }

    /**
     * 检查MIME类型是否被允许
     */
    public boolean isMimeTypeAllowed(String mimeType) {
        // 默认不启用 MIME 过滤，仅依赖危险后缀黑名单。
        if (!enableMimeTypeValidation) {
            return true;
        }
        if (mimeType == null || mimeType.trim().isEmpty()) {
            return false;
        }
        return allowedMimeTypes.contains(mimeType.toLowerCase().trim());
    }

    /**
     * 检查文件大小是否超限
     */
    public boolean isFileSizeValid(long fileSize) {
        return fileSize > 0 && fileSize <= maxFileSize;
    }

    /**
     * 获取格式化的最大文件大小描述
     */
    public String getMaxFileSizeDescription() {
        if (maxFileSize >= 1024 * 1024) {
            return (maxFileSize / (1024 * 1024)) + "MB";
        } else if (maxFileSize >= 1024) {
            return (maxFileSize / 1024) + "KB";
        } else {
            return maxFileSize + "B";
        }
    }

    /**
     * 获取默认允许的文件扩展名列表
     */
    private static List<String> getDefaultAllowedExtensions() {
        return Arrays.asList(
            // 图片文件（svg/svgz 为主动内容，已移至主动内容拒绝列表，不允许上传）
            "jpg", "jpeg", "png", "gif", "bmp", "webp", "ico", "tiff", "tif",
            // iOS相机图片格式
            "heic", "heif", "raw", "dng",
            // 文档文件
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "pages", "numbers", "keynote",
            // 压缩文件
            "zip", "rar", "7z", "tar", "gz",
            // 音频文件
            "mp3", "wav", "aac", "ogg", "flac", "m4a",
            // iOS音频格式
            "caf", "aiff", "alac",
            // Android音频格式
            "amr", "3gp", "opus",
            // 视频文件
            "mp4", "avi", "mov", "wmv", "flv", "mkv", "webm",
            // 移动端视频格式
            "3gp", "3g2", "m4v",
            // iOS视频格式（ProRes等）
            "prores",
            // 其他移动端常见格式
            "vcf", // 联系人文件
            "gpx", // GPS轨迹文件
            "kml", "kmz" // 地图文件
        );
    }

    /**
     * 获取默认危险文件扩展名列表
     */
    private static List<String> getDefaultDangerousExtensions() {
        return Arrays.asList(
            // 可执行文件
            "exe", "msi", "dmg", "app", "deb", "rpm",
            // 脚本文件
            "jsp", "php", "asp", "aspx", "sh", "bat", "cmd", "vbs", "ps1",
            // 网页文件
            "js", "html", "htm", "xml", "xhtml",
            // Java相关
            "jar", "war", "class", "java",
            // .NET相关
            "dll", "exe", "msi",
            // 其他危险文件
            "com", "cgi", "scr", "pif", "lnk", "reg", "hta"
        );
    }

    /**
     * 获取默认允许的MIME类型列表
     */
    private static List<String> getDefaultAllowedMimeTypes() {
        return Arrays.asList(
            // 通用二进制流（很多浏览器对未知类型会使用该值）
            "application/octet-stream",
            // 图片类型
            "image/jpeg", "image/png", "image/gif", "image/bmp", "image/webp", "image/svg+xml",
            "image/x-icon", "image/tiff", "image/vnd.adobe.photoshop",
            // iOS图片格式
            "image/heic", "image/heif", "image/x-canon-cr2", "image/x-adobe-dng",
            // 文档类型
            "application/pdf",
            "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "text/plain", "application/rtf",
            // iWork文档格式
            "application/vnd.apple.pages", "application/vnd.apple.numbers", "application/vnd.apple.keynote",
            // 压缩文件
            "application/zip", "application/x-rar-compressed", "application/x-7z-compressed",
            "application/x-tar", "application/gzip",
            // 音频文件
            "audio/mpeg", "audio/wav", "audio/aac", "audio/ogg", "audio/flac", "audio/mp4",
            // iOS音频格式
            "audio/x-caf", "audio/x-aiff", "audio/x-m4a",
            // Android音频格式
            "audio/amr", "audio/3gpp", "audio/opus",
            // 视频文件
            "video/mp4", "video/avi", "video/quicktime", "video/x-ms-wmv", "video/x-flv", 
            "video/x-matroska", "video/webm",
            // 移动端视频格式
            "video/3gpp", "video/3gpp2", "video/x-m4v",
            // 其他移动端格式
            "text/vcard", "text/x-vcard", // 联系人文件
            "application/gpx+xml", // GPS轨迹文件
            "application/vnd.google-earth.kml+xml", "application/vnd.google-earth.kmz" // 地图文件
        );
    }
}
