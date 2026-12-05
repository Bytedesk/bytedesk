/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.login_log;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.base.ExcelExportUtils;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录/改密审计日志接口（仅超级管理员，只读）。
 *
 * <p>权限：{@code hasAuthority('LOGIN_LOG_READ')} —— 只有超级管理员经
 * {@code UserConvertUtils#filterUserGrantedAuthorities} 自动获得该权限；Service 层再强校验 superUser。</p>
 *
 * <p>规划：docs/plans/2026-12-03-login-password-audit-log-plan.md §4.4</p>
 */
@Slf4j
@RestController
@AllArgsConstructor
@RequestMapping("/api/v1/login/log")
@Tag(name = "Login Log", description = "Login and password-change audit log APIs (super admin only)")
public class LoginLogRestController {

    /**
     * 与前端 LoginLogTable 列保持一致：时间、类别、方式、结果、失败原因、身份标识、用户名、昵称、手机号、邮箱、IP、归属地、渠道
     */
    private static final int[] EXPORT_COLUMN_WIDTHS = {20, 10, 16, 10, 24, 24, 18, 16, 18, 24, 18, 24, 14};

    private final LoginLogRestService loginLogRestService;

    private final MessageSource messageSource;

    @Operation(summary = "Query Login Logs", description = "Query login/password-change audit logs (super admin only)")
    @PreAuthorize(LoginLogPermissions.HAS_LOGIN_LOG_READ)
    @GetMapping("/query/org")
    public ResponseEntity<?> queryByOrg(LoginLogRequest request) {
        Page<LoginLogResponse> page = loginLogRestService.queryByOrg(request);
        return ResponseEntity.ok(JsonResult.success(page));
    }

    @Operation(summary = "Query Login Log by UID", description = "Query a single audit log entry (super admin only)")
    @PreAuthorize(LoginLogPermissions.HAS_LOGIN_LOG_READ)
    @GetMapping("/query/uid")
    public ResponseEntity<?> queryByUid(LoginLogRequest request) {
        LoginLogResponse log = loginLogRestService.queryByUid(request);
        return ResponseEntity.ok(JsonResult.success(log));
    }

    /**
     * 导出审计日志。表头 / 文件名按请求语言国际化；失败原因、类别、方式按 i18n key 翻译；
     * 手机号 / 邮箱默认脱敏（D4）。
     */
    @Operation(summary = "Export Login Logs", description = "Export login/password-change audit logs to Excel (super admin only)")
    @PreAuthorize(LoginLogPermissions.HAS_LOGIN_LOG_EXPORT)
    @GetMapping("/export")
    public Object export(LoginLogRequest request, HttpServletResponse response) {
        try {
            Locale locale = ExcelExportUtils.resolveLocale(request);
            String sheetName = localize("export.login.log.sheet", "Login Log", locale);
            String filePrefix = localize("export.login.log.file.prefix", "Login Log", locale);

            Page<LoginLogEntity> page = loginLogRestService.queryByOrgEntity(request);
            List<List<Object>> rows = page.getContent().stream()
                    .map(entity -> buildExportRow(entity, locale))
                    .collect(Collectors.toList());

            ExcelExportUtils.writeCustomExcel(
                    response,
                    request,
                    sheetName,
                    filePrefix,
                    buildExportHead(locale),
                    rows,
                    EXPORT_COLUMN_WIDTHS);
        } catch (Exception e) {
            log.error("export login log failed: {}", request, e);
            response.reset();
            response.setContentType("application/json");
            response.setCharacterEncoding("utf-8");
            String message = e.getMessage() != null ? e.getMessage() : e.toString();
            return JsonResult.error(message);
        }
        return "";
    }

    private List<List<String>> buildExportHead(Locale locale) {
        return List.of(
                List.of(localize("export.login.log.column.createdAt", "Created At", locale)),
                List.of(localize("export.login.log.column.category", "Category", locale)),
                List.of(localize("export.login.log.column.method", "Method", locale)),
                List.of(localize("export.login.log.column.result", "Result", locale)),
                List.of(localize("export.login.log.column.failReason", "Fail Reason", locale)),
                List.of(localize("export.login.log.column.identifier", "Identifier", locale)),
                List.of(localize("export.login.log.column.username", "Username", locale)),
                List.of(localize("export.login.log.column.nickname", "Nickname", locale)),
                List.of(localize("export.login.log.column.mobile", "Mobile", locale)),
                List.of(localize("export.login.log.column.email", "Email", locale)),
                List.of(localize("export.login.log.column.ip", "IP", locale)),
                List.of(localize("export.login.log.column.ipLocation", "IP Location", locale)),
                List.of(localize("export.login.log.column.channel", "Channel", locale)));
    }

    private List<Object> buildExportRow(LoginLogEntity entity, Locale locale) {
        LoginLogExcel excel = loginLogRestService.convertToExcel(entity);
        return Arrays.asList(
                nullableToEmpty(excel.getCreatedAt()),
                nullableToEmpty(localizeValue("i18n.login.log.category." + entity.getCategory(), entity.getCategory(), locale)),
                nullableToEmpty(localizeValue("i18n.login.log.method." + entity.getMethod(), entity.getMethod(), locale)),
                nullableToEmpty(localizeValue("i18n.login.log.result." + entity.getResult(), entity.getResult(), locale)),
                nullableToEmpty(localizeValue(excel.getFailReason(), excel.getFailReason(), locale)),
                nullableToEmpty(excel.getIdentifier()),
                nullableToEmpty(excel.getUsername()),
                nullableToEmpty(excel.getNickname()),
                nullableToEmpty(excel.getMobile()),
                nullableToEmpty(excel.getEmail()),
                nullableToEmpty(excel.getIp()),
                nullableToEmpty(excel.getIpLocation()),
                nullableToEmpty(excel.getChannel()));
    }

    /**
     * 与 ActionRestController#localizeActionValue 行为一致：
     * 以 i18n. 开头的 key 翻译为当前语言（支持 | 分隔传参），其余原样返回。
     */
    private String localizeValue(String value, String fallback, Locale locale) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        if (!value.startsWith(I18Consts.I18N_PREFIX)) {
            return value;
        }
        String[] parts = value.split("\\|");
        String[] args = parts.length > 1 ? Arrays.copyOfRange(parts, 1, parts.length) : null;
        return messageSource.getMessage(parts[0], args, fallback, locale);
    }

    private String localize(String key, String defaultMessage, Locale locale) {
        return messageSource.getMessage(key, null, defaultMessage, locale);
    }

    private String nullableToEmpty(String value) {
        return value == null ? "" : value;
    }
}
