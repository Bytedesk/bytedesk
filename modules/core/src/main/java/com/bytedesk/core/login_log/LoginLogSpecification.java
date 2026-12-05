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

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * 登录/改密审计日志查询条件。
 *
 * <p>不做 orgUid 强制过滤：登录失败的用户可能还没有组织，且本接口仅超级管理员可用（在 Service 层强校验）。
 * 如需按组织筛选，前端可传 orgUid，此处按快照列精确匹配。</p>
 */
public final class LoginLogSpecification {

    private LoginLogSpecification() {
    }

    public static Specification<LoginLogEntity> search(LoginLogRequest request) {
        return (Root<LoginLogEntity> root, jakarta.persistence.criteria.CriteriaQuery<?> query, CriteriaBuilder cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(cb.isFalse(root.get("deleted")));

            if (StringUtils.hasText(request.getCategory())) {
                predicates.add(cb.equal(root.get("category"), request.getCategory()));
            }
            if (StringUtils.hasText(request.getResult())) {
                predicates.add(cb.equal(root.get("result"), request.getResult()));
            }
            if (StringUtils.hasText(request.getMethod())) {
                predicates.add(cb.equal(root.get("method"), request.getMethod()));
            }
            if (StringUtils.hasText(request.getIdentifierType())) {
                predicates.add(cb.equal(root.get("identifierType"), request.getIdentifierType()));
            }
            if (StringUtils.hasText(request.getFailReason())) {
                predicates.add(cb.like(root.get("failReason"), "%" + request.getFailReason().trim() + "%"));
            }
            if (StringUtils.hasText(request.getTargetUserUid())) {
                predicates.add(cb.equal(root.get("userUid"), request.getTargetUserUid().trim()));
            }
            if (StringUtils.hasText(request.getOrgUid())) {
                predicates.add(cb.equal(root.get("orgUid"), request.getOrgUid().trim()));
            }
            if (StringUtils.hasText(request.getIp())) {
                predicates.add(cb.like(root.get("ip"), "%" + request.getIp().trim() + "%"));
            }
            if (StringUtils.hasText(request.getIpLocation())) {
                predicates.add(cb.like(root.get("ipLocation"), "%" + request.getIpLocation().trim() + "%"));
            }

            // 关键字同时匹配五个身份列；like 模式在 Java 侧拼接，避免跨数据库 concat 方言差异
            if (StringUtils.hasText(request.getKeyword())) {
                String pattern = "%" + request.getKeyword().trim() + "%";
                List<Predicate> keywordPredicates = new ArrayList<>();
                keywordPredicates.add(cb.like(root.get("identifier"), pattern));
                keywordPredicates.add(cb.like(root.get("username"), pattern));
                keywordPredicates.add(cb.like(root.get("nickname"), pattern));
                keywordPredicates.add(cb.like(root.get("mobile"), pattern));
                keywordPredicates.add(cb.like(root.get("email"), pattern));
                predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }

            // 时间范围按 createdAt（BaseRequest.startAt / endAt）
            if (request.getStartAt() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), request.getStartAt()));
            }
            if (request.getEndAt() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), request.getEndAt()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
