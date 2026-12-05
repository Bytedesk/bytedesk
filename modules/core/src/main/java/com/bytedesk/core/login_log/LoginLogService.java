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

import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.core.ip.IpService;
import com.bytedesk.core.ip.IpUtils;
import com.bytedesk.core.rbac.user.UserDetailsImpl;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录 / 登录尝试 / 修改密码 审计日志写入口。
 *
 * <p>用法（在 Controller 内，所有 return 之前）：</p>
 *
 * <pre>{@code
 * LoginLogService.Recorder recorder = loginLogService.begin(
 *         LoginMethodEnum.USERNAME, LoginLogIdentifierTypeEnum.USERNAME, authRequest.getUsername(), request);
 * // 失败分支：记录后返回原响应
 * return recorder.failure(I18Consts.I18N_AUTH_CAPTCHA_ERROR,
 *         () -> ResponseEntity.ok(JsonResult.error(I18Consts.I18N_AUTH_CAPTCHA_ERROR, -1, false)));
 * // 成功分支
 * recorder.success(user);
 * return ResponseEntity.ok(JsonResult.success(authResponse));
 * }</pre>
 *
 * <p>设计约束：</p>
 * <ul>
 *   <li>审计写入失败（DB 异常等）只打 warn，<b>绝不改变</b>登录/改密接口的原有响应；</li>
 *   <li>绝不记录密码明文、AES 密文、passwordSalt、验证码、access token、OAuth code/ticket；</li>
 *   <li>超长字段按列长度截断，避免 insert 失败；</li>
 *   <li>同步写入（不用 @Async）：需要读 HttpServletRequest 取 IP/UA。</li>
 * </ul>
 *
 * <p>规划：docs/plans/2026-12-03-login-password-audit-log-plan.md §4.2</p>
 */
@Slf4j
@Service
@AllArgsConstructor
public class LoginLogService {

    private final LoginLogRepository loginLogRepository;

    private final IpService ipService;

    private final UidUtils uidUtils;

    // ---- 列长度（与 LoginLogEntity @Column 保持一致） ----
    static final int MAX_IDENTIFIER = 255;
    static final int MAX_USERNAME = 64;
    static final int MAX_NICKNAME = 64;
    static final int MAX_MOBILE = 32;
    static final int MAX_EMAIL = 128;
    static final int MAX_UID = 64;
    static final int MAX_IP = 64;
    static final int MAX_IP_LOCATION = 255;
    static final int MAX_CHANNEL = 32;
    static final int MAX_USER_AGENT = 512;
    static final int MAX_FAIL_REASON = 64;

    // =====================================================================
    // 上下文构造
    // =====================================================================

    /**
     * 构造一次尝试的记录上下文。此方法本身不写库，只采集 IP / 归属地 / UA / 渠道等请求级信息。
     *
     * @param method         登录/改密方式
     * @param identifierType 用户提交的身份标识类型
     * @param identifier     用户提交的身份标识（用户名 / 手机号 / 邮箱 / openid），不会记录密码
     * @param request        当前 HTTP 请求，可为 null（非 Web 线程）
     */
    public Recorder begin(LoginMethodEnum method, LoginLogIdentifierTypeEnum identifierType, String identifier,
            HttpServletRequest request) {
        return begin(method, identifierType, identifier, request, null);
    }

    /**
     * 同上，并显式指定客户端渠道（部分 OAuth 请求体没有 channel 字段时使用）。
     */
    public Recorder begin(LoginMethodEnum method, LoginLogIdentifierTypeEnum identifierType, String identifier,
            HttpServletRequest request, String channel) {
        LoginLogEntity entity = LoginLogEntity.builder().build();
        entity.setCategory(categoryOf(method).name());
        entity.setMethod(method.name());
        entity.setIdentifierType(identifierType == null ? null : identifierType.name());
        entity.setIdentifier(truncate(identifier, MAX_IDENTIFIER));
        if (request != null) {
            fillRequestContext(entity, request);
        }
        entity.setChannel(truncate(StringUtils.hasText(channel) ? channel.trim() : null, MAX_CHANNEL));
        return new Recorder(entity);
    }

    /**
     * 带命中的用户信息与渠道/平台，构造记录上下文（用于「已知道登录的是谁」的场景，如改密接口）。
     */
    public Recorder beginForUser(LoginMethodEnum method, LoginLogIdentifierTypeEnum identifierType, String identifier,
            HttpServletRequest request, UserEntity targetUser, String channel, String platform) {
        Recorder recorder = begin(method, identifierType, identifier, request, channel);
        recorder.entity.setPlatform(truncate(platform, 32));
        if (targetUser != null) {
            recorder.snapshot(targetUser);
            // 登录/改密的目标账号还没建组织时 orgUid 可能为空，保持 null 即可
        }
        return recorder;
    }

    private void fillRequestContext(LoginLogEntity entity, HttpServletRequest request) {
        try {
            String ip = IpUtils.getClientIp(request);
            entity.setIp(truncate(ip, MAX_IP));
            if (StringUtils.hasText(ip)) {
                entity.setIpLocation(truncate(ipService.getIpLocation(ip), MAX_IP_LOCATION));
            }
        } catch (Exception e) {
            log.warn("login log: failed to resolve ip/location, {}", e.getMessage());
        }
        try {
            entity.setUserAgent(truncate(request.getHeader("User-Agent"), MAX_USER_AGENT));
        } catch (Exception e) {
            log.warn("login log: failed to read user-agent, {}", e.getMessage());
        }
    }

    private static LoginLogCategoryEnum categoryOf(LoginMethodEnum method) {
        if (method == null) {
            return LoginLogCategoryEnum.LOGIN;
        }
        switch (method) {
            case PASSWORD_CHANGE:
            case PASSWORD_RESET:
            case PASSWORD_ADMIN_RESET:
                return LoginLogCategoryEnum.PASSWORD;
            default:
                return LoginLogCategoryEnum.LOGIN;
        }
    }

    // =====================================================================
    // Recorder
    // =====================================================================

    /**
     * 一次尝试的记录器：持有上下文，提供 success / failure 两个终结操作。
     * 非线程安全，仅在当前请求线程内使用。
     */
    public final class Recorder {

        private final LoginLogEntity entity;

        private boolean finished = false;

        private Recorder(LoginLogEntity entity) {
            this.entity = entity;
        }

        /** 当前上下文（仅用于测试断言） */
        LoginLogEntity context() {
            return entity;
        }

        /** 补充命中用户快照；可在 success/failure 之前多次调用，后调用覆盖 */
        public Recorder withUser(UserEntity user) {
            if (user != null) {
                snapshot(user);
            }
            return this;
        }

        /** 同上，直接使用登录成功后的 Authentication principal，避免额外查库 */
        public Recorder withUser(UserDetailsImpl user) {
            if (user != null) {
                snapshot(user);
            }
            return this;
        }

        /** 补充客户端渠道 / 平台 */
        public Recorder withChannel(String channel) {
            if (StringUtils.hasText(channel)) {
                entity.setChannel(truncate(channel.trim(), MAX_CHANNEL));
            }
            return this;
        }

        /**
         * 补充 / 覆盖用户提交的身份标识（如第三方登录在 provider 校验成功后才能拿到 openid / email，
         * 而 code / ticket 本身是敏感凭证不可记录）。
         */
        public Recorder withRouterIdentifier(LoginLogIdentifierTypeEnum identifierType, String identifier) {
            if (identifierType != null) {
                entity.setIdentifierType(identifierType.name());
            }
            if (StringUtils.hasText(identifier)) {
                entity.setIdentifier(truncate(identifier, MAX_IDENTIFIER));
            }
            return this;
        }

        public Recorder withPlatform(String platform) {
            if (StringUtils.hasText(platform)) {
                entity.setPlatform(truncate(platform.trim(), 32));
            }
            return this;
        }

        /** 管理员重置他人密码时记录操作者 */
        public Recorder withOperator(UserEntity operator) {
            if (operator != null) {
                entity.setOperatorUid(truncate(operator.getUid(), MAX_UID));
            }
            return this;
        }

        /** 附加额外 JSON 上下文（禁止放密码/密文/盐/验证码/token） */
        public Recorder withExtra(String extraJson) {
            if (StringUtils.hasText(extraJson)) {
                entity.setExtra(truncate(extraJson, com.bytedesk.core.constant.BytedeskConsts.COLUMN_EXTRA_LENGTH));
            }
            return this;
        }

        // ---- 终结操作 ----

        /** 记录成功并写库 */
        public void success(UserEntity user) {
            if (user != null) {
                snapshot(user);
            }
            finish(LoginLogResultEnum.SUCCESS, null);
        }

        /** 记录成功（登录链路：直接使用 Authentication principal） */
        public void success(UserDetailsImpl user) {
            if (user != null) {
                snapshot(user);
            }
            finish(LoginLogResultEnum.SUCCESS, null);
        }

        /** 记录成功（无用户对象，例如 accessToken 校验通过但主体信息不可得） */
        public void successWithoutUser() {
            finish(LoginLogResultEnum.SUCCESS, null);
        }

        /** 记录失败，返回给定响应 */
        public <T> T failure(String failReason, Supplier<T> response) {
            finish(LoginLogResultEnum.FAILURE, failReason);
            return response.get();
        }

        /** 记录失败，返回给定响应（直接传值版） */
        public <T> T failure(String failReason, T response) {
            finish(LoginLogResultEnum.FAILURE, failReason);
            return response;
        }

        /**
         * 记录失败，随后由调用方继续抛出原异常（用于 provider 调用抛 RuntimeException 的场景：
         * 保持原有异常传播行为不变，仅额外落一条审计）。
         */
        public void failure(String failReason) {
            finish(LoginLogResultEnum.FAILURE, failReason);
        }

        private void finish(LoginLogResultEnum result, String failReason) {
            if (finished) {
                // 同一上下文只允许写一次，避免双重记录
                return;
            }
            finished = true;
            entity.setResult(result.name());
            entity.setFailReason(result == LoginLogResultEnum.FAILURE ? truncate(failReason, MAX_FAIL_REASON) : null);
            try {
                entity.setUid(uidUtils.getUid());
                loginLogRepository.save(entity);
            } catch (Exception e) {
                // 审计失败不能影响登录/改密主流程
                log.warn("login log: failed to persist audit record, method={}, result={}, reason={}",
                        entity.getMethod(), entity.getResult(), e.getMessage());
            }
        }

        private void snapshot(UserEntity user) {
            entity.setUserUid(truncate(user.getUid(), MAX_UID));
            entity.setUsername(truncate(user.getUsername(), MAX_USERNAME));
            entity.setNickname(truncate(user.getNickname(), MAX_NICKNAME));
            entity.setMobile(truncate(user.getMobile(), MAX_MOBILE));
            entity.setEmail(truncate(user.getEmail(), MAX_EMAIL));
            if (!StringUtils.hasText(entity.getOrgUid())) {
                entity.setOrgUid(truncate(user.getOrgUid(), MAX_UID));
            }
            if (!StringUtils.hasText(entity.getOperatorUid())) {
                entity.setOperatorUid(truncate(user.getUid(), MAX_UID));
            }
        }

        private void snapshot(UserDetailsImpl user) {
            entity.setUserUid(truncate(user.getUid(), MAX_UID));
            entity.setUsername(truncate(user.getUsername(), MAX_USERNAME));
            entity.setNickname(truncate(user.getNickname(), MAX_NICKNAME));
            entity.setMobile(truncate(user.getMobile(), MAX_MOBILE));
            entity.setEmail(truncate(user.getEmail(), MAX_EMAIL));
            if (!StringUtils.hasText(entity.getOrgUid())) {
                entity.setOrgUid(truncate(user.getOrgUid(), MAX_UID));
            }
            if (!StringUtils.hasText(entity.getOperatorUid())) {
                entity.setOperatorUid(truncate(user.getUid(), MAX_UID));
            }
            if (!StringUtils.hasText(entity.getPlatform())) {
                entity.setPlatform(truncate(user.getPlatform(), 32));
            }
        }
    }

    // =====================================================================
    // 直接写入（不经 Recorder，供批量/测试/特殊场景使用）
    // =====================================================================

    /**
     * 直接保存一条已构造好的记录；失败只 warn。
     */
    public void saveQuietly(LoginLogEntity entity) {
        try {
            if (!StringUtils.hasText(entity.getUid())) {
                entity.setUid(uidUtils.getUid());
            }
            loginLogRepository.save(entity);
        } catch (Exception e) {
            log.warn("login log: failed to persist audit record, method={}, reason={}",
                    entity.getMethod(), e.getMessage());
        }
    }

    /**
     * 手机号脱敏：保留国家码与后 4 位，中间打码。为空或过短时原样返回。
     */
    public static String maskMobile(String mobile) {
        if (!StringUtils.hasText(mobile) || mobile.length() < 7) {
            return mobile;
        }
        int keepTail = 4;
        int maskStart = Math.min(3, mobile.length() - keepTail - 1);
        String head = mobile.substring(0, maskStart);
        String tail = mobile.substring(mobile.length() - keepTail);
        return head + "*".repeat(mobile.length() - keepTail - maskStart) + tail;
    }

    /**
     * 邮箱脱敏：local 部分仅保留首字符，域名保留。
     */
    public static String maskEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return email;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return email;
        }
        String local = email.substring(0, at);
        String domain = email.substring(at);
        String head = local.length() <= 1 ? local : local.substring(0, 1);
        return head + "***" + domain;
    }

    static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
