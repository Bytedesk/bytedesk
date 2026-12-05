/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-01-08 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-19 10:03:29
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.push;

import java.util.Optional;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import com.bytedesk.core.push.service.PushSendService;
import com.bytedesk.core.ip.IpUtils;
import com.bytedesk.core.push.service.PushSendResult;
import com.bytedesk.core.rbac.auth.AuthRequest;
import com.bytedesk.core.utils.CountryCodeUtils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Push业务服务 - 处理业务逻辑
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {
    
    private final PushRepository pushRepository;
    private final PushFilterService pushFilterService;
    private final PushSendService pushSendService;
    private final PushExpireCacheService pushExpireCacheService;
    private final PushCodeAttemptService pushCodeAttemptService;
   
    /**
     * 发送验证码
     */
    public PushSendResult sendCode(AuthRequest authRequest, HttpServletRequest request) {
        return pushSendService.sendCode(authRequest, request);
    }

    /**
     * 验证验证码
     */
    public Boolean validateCode(String receiver, String code, HttpServletRequest request) {
        return verifyCode(receiver, null, code, request);
    }

    public Boolean validateCode(String receiver, String country, String code, HttpServletRequest request) {
        return verifyCode(receiver, CountryCodeUtils.normalize(country), code, request);
    }

    private boolean verifyCode(String receiver, String country, String code, HttpServletRequest request) {
        Assert.notNull(request, "HttpServletRequest cannot be null");
        if (!StringUtils.hasText(receiver) || receiver.length() > 254
                || !StringUtils.hasText(code) || code.length() > 128) {
            log.debug("Verification rejected: missing identity or invalid code format");
            return false;
        }
        String identity = receiver.trim();
        try {
            String reservation = pushCodeAttemptService.reserve(identity, country);
            Optional<PushEntity> candidate = country == null
                    ? pushRepository.findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(
                            PushStatusEnum.PENDING.name(), identity, code)
                    : findByStatusAndReceiverAndCountryAndContent(PushStatusEnum.PENDING.name(), identity, country, code);
            if (!pushCodeAttemptService.complete(reservation, candidate.orElse(null))) {
                log.debug("Verification rejected");
                return false;
            }
            PushEntity push = candidate.orElseThrow();
            ZonedDateTime now = ZonedDateTime.now();
            ZonedDateTime oldest = now.minusNanos(
                    PushExpireCacheService.getExpireTtlMillis(push.getType()) * 1_000_000L);
            if (pushRepository.consumeCode(push.getId(), push.getVersion(), now, oldest) != 1) {
                log.debug("Verification rejected: code changed or was already consumed");
                return false;
            }
            try {
                pushExpireCacheService.remove(push.getUid());
                pushFilterService.removeIpLastSentTime(IpUtils.getClientIp(request));
            } catch (DataAccessException e) {
                log.warn("Verified code cache cleanup failed, uid={}, error={}",
                        push.getUid(), e.getClass().getSimpleName());
            }
            return true;
        } catch (PushCodeVerificationException e) {
            if (e.isLocked()) {
                ZonedDateTime before = Instant.ofEpochMilli(e.getRevokedBefore()).atZone(ZoneOffset.UTC);
                try {
                    if (country == null) {
                        pushRepository.revokeEmailCodes(identity.toLowerCase(Locale.ROOT), before);
                    } else {
                        pushRepository.revokeMobileCodes(identity, country, before);
                    }
                } catch (DataAccessException failure) {
                    log.error("Failed to revoke locked verification codes: {}", failure.getClass().getSimpleName());
                    throw new PushCodeVerificationException(0);
                }
                log.debug("Verification rejected: attempt budget exhausted");
            }
            throw e;
        }
    }

    /**
     * 检查是否存在指定状态、类型和接收者的记录
     */
    public Boolean existsByStatusAndTypeAndReceiver(String type, String receiver) {
        return pushRepository.existsByStatusAndTypeAndReceiver(PushStatusEnum.PENDING.name(), type, receiver);
    }

    // =============== 内部辅助方法 ===============

    private Optional<PushEntity> findByStatusAndReceiverAndCountryAndContent(String status, String receiver, String country, String content) {
        Optional<PushEntity> pushOptional = pushRepository.findTopByStatusAndReceiverAndCountryAndContentOrderByUpdatedAtDesc(
                status,
                receiver,
                country,
                content);
        if (pushOptional.isPresent()) {
            return pushOptional;
        }
        if (CountryCodeUtils.DEFAULT_COUNTRY.equals(country)) {
            return pushRepository.findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(status, receiver, content)
                    .filter(push -> !StringUtils.hasText(push.getCountry()));
        }
        return Optional.empty();
    }
}
