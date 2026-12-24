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

import java.util.Map;
import java.util.Set;

import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.core.system_config.SystemConfigConsts;
import com.bytedesk.core.system_config.SystemConfigRestService;
import com.bytedesk.core.system_config.enums.SystemConfigKeyEnum;
import com.bytedesk.core.system_config.utils.PlatformSecretUtils;

/**
 * 实时语音两级配置解析：组织覆盖 > 平台 SystemConfig 覆盖 > properties/代码默认值。
 *
 * <p>本类只负责「平台层 + 静态层」以及解密/校验，不直接读取组织 KV，
 * 由调用方传入组织覆盖 Map（避免 core 层两个配置服务互相依赖形成环）。
 * 每项 key 独立解析，某项缺组织值不影响其它项。</p>
 */
@Component
public class RealtimeVoiceConfigResolver {

    /**
     * 平台覆盖值来源。SystemConfigRestService 反向依赖本类（静态默认值/allowlist），
     * 此处用 @Lazy 打破构造期双向依赖：仅在首次真正读取平台覆盖值时才解析代理，
     * 届时两边 bean 均已就绪。
     */
    private final SystemConfigRestService systemConfigRestService;

    private final Environment environment;

    public RealtimeVoiceConfigResolver(@Lazy SystemConfigRestService systemConfigRestService, Environment environment) {
        this.systemConfigRestService = systemConfigRestService;
        this.environment = environment;
    }

    /** 当前生效的上游 host allowlist（每次调用读取，允许 properties 热更新） */
    public Set<String> allowedHosts() {
        return RealtimeVoiceWsUrlValidator.resolveAllowedHosts(environment);
    }

    /**
     * 平台层覆盖值（密文原样），供组织配置清单计算「下一层生效值」时使用。
     */
    public Map<String, String> platformOverrides() {
        return systemConfigRestService.getOverrideValues(SystemConfigConsts.PLATFORM_CONFIG_ORG_UID);
    }

    /**
     * 解析实时语音 API Key 明文。优先使用组织覆盖，其次平台覆盖，最后静态 properties。
     *
     * <p>fail closed：DB 值为明文、密文格式非法或解密后仍是密文时抛出
     * {@link RealtimeVoiceConfigException}，绝不把不可信值当 API Key 返回。</p>
     *
     * @param orgOverrides 组织覆盖 Map（可为 null，表示无组织身份/DEBUG 模式）
     * @return 明文 key；三级均未配置返回 null
     */
    public String resolveApiKey(Map<String, String> orgOverrides) {
        String orgValue = orgOverrides == null ? null : orgOverrides.get(RealtimeVoiceConfigConsts.KEY_API_KEY);
        if (StringUtils.hasText(orgValue)) {
            return decryptOrFail(orgValue, "organization");
        }
        String platformValue = platformOverrides().get(RealtimeVoiceConfigConsts.KEY_API_KEY);
        if (StringUtils.hasText(platformValue)) {
            return decryptOrFail(platformValue, "platform");
        }
        for (String property : RealtimeVoiceConfigConsts.API_KEY_FALLBACK_PROPERTIES) {
            String value = environment.getProperty(property);
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    /**
     * 解析上游地址：组织 > 平台 > properties 默认。返回值已通过 host allowlist 校验，
     * 非法时抛出 {@link RealtimeVoiceConfigException}。
     */
    public String resolveWsUrl(Map<String, String> orgOverrides) {
        String value = firstNonBlank(
                orgOverrides == null ? null : orgOverrides.get(RealtimeVoiceConfigConsts.KEY_WS_URL),
                platformOverrides().get(RealtimeVoiceConfigConsts.KEY_WS_URL),
                environment.getProperty(RealtimeVoiceConfigConsts.PROPERTY_WS_URL, RealtimeVoiceConfigConsts.DEFAULT_WS_URL));
        String error = RealtimeVoiceWsUrlValidator.validate(value, allowedHosts());
        if (error != null) {
            throw new RealtimeVoiceConfigException("invalid realtime upstream url: " + error);
        }
        return value;
    }

    /** 解析工作组语音回答约束后缀：组织 > 平台 > 内置默认文案 */
    public String resolveInstructionsSuffix(Map<String, String> orgOverrides) {
        return firstNonBlank(
                orgOverrides == null ? null : orgOverrides.get(RealtimeVoiceConfigConsts.KEY_INSTRUCTIONS_SUFFIX),
                platformOverrides().get(RealtimeVoiceConfigConsts.KEY_INSTRUCTIONS_SUFFIX),
                RealtimeVoiceConfigConsts.DEFAULT_INSTRUCTIONS_SUFFIX);
    }

    /** 解析工作组默认人设：组织 > 平台 > 内置默认文案 */
    public String resolveDefaultInstructions(Map<String, String> orgOverrides) {
        return firstNonBlank(
                orgOverrides == null ? null : orgOverrides.get(RealtimeVoiceConfigConsts.KEY_DEFAULT_INSTRUCTIONS),
                platformOverrides().get(RealtimeVoiceConfigConsts.KEY_DEFAULT_INSTRUCTIONS),
                RealtimeVoiceConfigConsts.DEFAULT_WORKGROUP_INSTRUCTIONS);
    }

    /**
     * 平台层静态默认值，供 SystemConfig 清单展示（敏感 key 返回 null）。
     */
    public String platformStaticDefault(SystemConfigKeyEnum keyEnum) {
        switch (keyEnum) {
            case AI_TTS_REALTIME_WS_URL:
                return environment.getProperty(RealtimeVoiceConfigConsts.PROPERTY_WS_URL, RealtimeVoiceConfigConsts.DEFAULT_WS_URL);
            case AI_TTS_REALTIME_INSTRUCTIONS_SUFFIX:
                return RealtimeVoiceConfigConsts.DEFAULT_INSTRUCTIONS_SUFFIX;
            case AI_TTS_REALTIME_DEFAULT_INSTRUCTIONS:
                return RealtimeVoiceConfigConsts.DEFAULT_WORKGROUP_INSTRUCTIONS;
            default:
                return null;
        }
    }

    private String decryptOrFail(String stored, String level) {
        if (!PlatformSecretUtils.isEncrypted(stored)) {
            throw new RealtimeVoiceConfigException("realtime api key from " + level + " is not encrypted");
        }
        String plain = PlatformSecretUtils.decrypt(stored);
        if (!StringUtils.hasText(plain) || PlatformSecretUtils.isEncrypted(plain)) {
            throw new RealtimeVoiceConfigException("realtime api key from " + level + " could not be decrypted");
        }
        return plain;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }
}
