/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-03-13 12:09:46
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-06-28 13:28:22
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.starter.service;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import org.apache.commons.io.IOUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.util.StringUtils;

import freemarker.template.Configuration;
import freemarker.template.Template;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * only used for development
 * 页面模板静态化，仅用于开发阶段
 *
 * 模板通过 spring.freemarker.template-loader-path（classpath:/templates/ftl/）加载，
 * 以便在 IDE（target/classes）与可执行 jar（nested:/...jar!/BOOT-INF/classes/）两种运行方式下均可工作；
 * 生成的 html 仅在 classpath 为可写的文件系统目录时落盘，jar 内运行时跳过写文件。
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class PageTemplateService {

    private static final String htmlSavePath = "/templates/";
    private static final String staticSavePath = "/static/";
    private static final String templatePath = "/templates/ftl/";
    private static final String[] LANGS = {"zh-CN", "zh-TW", "en"};

    /** 仅允许字母/数字/-_. 组成的相对模板名，防止路径穿越 */
    private static final Pattern SAFE_TEMPLATE_NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_\\-./]*$");

    private final Configuration configuration;

    public void toHtml(String tempName) {
        if (!isSafeTemplateName(tempName)) {
            log.warn("toHtml skipped, unsafe tempName: {}", tempName);
            return;
        }
        try {
            Template template = loadTemplate(tempName);
            Map<String, Object> map = new HashMap<>();
            String content = FreeMarkerTemplateUtils.processTemplateIntoString(template, map);
            writeHtml(content, htmlSavePath + tempName + ".html");
        } catch (Exception e) {
            log.error("toHtml failed, tempName {}", tempName, e);
        }
    }

    /**
     * Generate multilingual static page versions.
     * @param tempName template base name
     */
    public void toHtmlMulti(String tempName) {
        if (!isSafeTemplateName(tempName)) {
            log.warn("toHtmlMulti skipped, unsafe tempName: {}", tempName);
            return;
        }
        for (String lang : LANGS) {
            try {
                Template template = loadTemplate(tempName);
                Map<String, Object> map = new HashMap<>();
                map.put("lang", lang);
                Map<String, String> i18nMap = loadI18nProperties("i18n/messages_" + lang + ".properties");
                i18nMap.putAll(loadI18nProperties("i18n/messages_meta_" + lang + ".properties"));
                map.put("i18n", i18nMap);
                String content = FreeMarkerTemplateUtils.processTemplateIntoString(template, map);

                writeHtml(content, htmlSavePath + lang + "/" + tempName + ".html");
                writeHtml(content, staticSavePath + lang + "/" + tempName + ".html");
            } catch (Exception e) {
                log.error("Generate multilingual page failed for tempName {} lang {}", tempName, lang, e);
            }
        }
    }

    private Template loadTemplate(String tempName) throws IOException {
        // spring.freemarker.template-loader-path=classpath:/templates/ftl/ 已由 FreeMarkerConfigurer 注册，
        // 直接按相对路径取模板；不要再调用 setDirectoryForTemplateLoading，它会覆盖共享 Configuration 的 loader
        return configuration.getTemplate(tempName + ".ftl");
    }

    private Map<String, String> loadI18nProperties(String resourcePath) {
        Map<String, String> map = new HashMap<>();
        ClassPathResource resource = new ClassPathResource(templatePath + resourcePath);
        if (!resource.exists()) {
            log.debug("i18n file not found: {}", templatePath + resourcePath);
            return map;
        }
        try (InputStream inputStream = resource.getInputStream();
                InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            Properties props = new Properties();
            props.load(reader);
            for (String name : props.stringPropertyNames()) {
                map.put(name, props.getProperty(name));
            }
        } catch (IOException e) {
            log.error("Load i18n file error: {}", templatePath + resourcePath, e);
        }
        return map;
    }

    /**
     * 将生成结果写入 classes 目录下的相对路径；仅在 classpath 为文件系统目录（开发环境）时生效
     */
    private void writeHtml(String content, String relativePath) throws IOException {
        File classesDir = resolveWritableClassesDir();
        if (classesDir == null) {
            log.debug("skip writing static page {}, classpath is not a writable directory", relativePath);
            return;
        }
        Path root = Paths.get(classesDir.getAbsolutePath()).normalize();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            log.warn("skip writing static page outside classes dir: {}", relativePath);
            return;
        }
        File parent = target.toFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            log.warn("mkdirs failed: {}", parent.getAbsolutePath());
            return;
        }
        try (InputStream inputStream = IOUtils.toInputStream(content, StandardCharsets.UTF_8);
                FileOutputStream out = new FileOutputStream(target.toFile())) {
            IOUtils.copy(inputStream, out);
        }
        log.debug("savePath {}", target);
    }

    /**
     * 返回可写的 classes 根目录；打包为 jar 运行时返回 null
     */
    private File resolveWritableClassesDir() {
        try {
            URL root = this.getClass().getResource("/");
            if (root == null || !"file".equalsIgnoreCase(root.getProtocol())) {
                return null;
            }
            File dir = new File(root.toURI());
            return dir.isDirectory() && dir.canWrite() ? dir : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private boolean isSafeTemplateName(String tempName) {
        return StringUtils.hasText(tempName)
                && SAFE_TEMPLATE_NAME.matcher(tempName).matches()
                && !tempName.contains("..");
    }

    public void checkAndCreateFolder(String classpath, String folderPath) {
        File directory = new File(classpath + folderPath);
        if (!directory.exists()) {
            boolean success = directory.mkdirs();
            if (success) {
                log.info("Directory created successfully at: {}", directory.getAbsolutePath());
            } else {
                log.error("Failed to create directory at: {}", directory.getAbsolutePath());
            }
        } else {
            log.debug("Directory already exists at: {}", directory.getAbsolutePath());
        }
    }

}
