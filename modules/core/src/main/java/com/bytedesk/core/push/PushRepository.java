/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-04-25 15:42:24
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-08 21:56:44
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.push;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.ZonedDateTime;

public interface PushRepository extends JpaRepository<PushEntity, Long>, JpaSpecificationExecutor<PushEntity> {

    Optional<PushEntity> findByUid(String uid);

    List<PushEntity> findByStatus(String status);

    Optional<PushEntity> findByStatusAndReceiverAndContent(String status, String receiver, String content);

    @Transactional
    @Modifying
    @Query("""
            update PushEntity p set p.status = 'CONFIRMED', p.updatedAt = :now, p.version = p.version + 1
            where p.id = :id and p.version = :version and p.status = 'PENDING'
            and p.sendSuccess = true and p.deleted = false and p.updatedAt > :oldest
            """)
    int consumeCode(@Param("id") long id, @Param("version") int version,
            @Param("now") ZonedDateTime now, @Param("oldest") ZonedDateTime oldest);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("""
            update PushEntity p set p.status = 'EXPIRED', p.version = p.version + 1
            where lower(p.receiver) = :receiver and p.status = 'PENDING' and p.createdAt <= :before
            """)
    int revokeEmailCodes(@Param("receiver") String receiver, @Param("before") ZonedDateTime before);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("""
            update PushEntity p set p.status = 'EXPIRED', p.version = p.version + 1
            where p.receiver = :receiver and p.status = 'PENDING' and p.createdAt <= :before
            and (p.country = :country or (:country = '86' and (p.country is null or p.country = '')))
            """)
    int revokeMobileCodes(@Param("receiver") String receiver, @Param("country") String country,
            @Param("before") ZonedDateTime before);

    Optional<PushEntity> findTopByStatusAndReceiverAndCountryAndContentOrderByUpdatedAtDesc(
            String status,
            String receiver,
            String country,
            String content);

    Optional<PushEntity> findTopByStatusAndReceiverAndContentOrderByUpdatedAtDesc(
            String status,
            String receiver,
            String content);

    // 注意：历史上同一 deviceUid 可能存在多条记录，这里提供按更新时间倒序取最新一条，避免非唯一结果异常
    Optional<PushEntity> findTopByDeviceUidAndStatusAndTypeOrderByUpdatedAtDesc(String deviceUid, String status,
            String type);

    Optional<PushEntity> findTopByDeviceUidAndTypeOrderByUpdatedAtDesc(String deviceUid, String type);

    Optional<PushEntity> findByDeviceUidAndContent(String deviceUid, String code);

    Boolean existsByStatusAndTypeAndReceiver(String status, String type, String receiver);

    Boolean existsByStatusAndTypeAndReceiverAndContent(String status, String type, String receiver,
            String content);

    /**
     * 将一批 UID 的状态从 oldStatus 更新为 newStatus（用于 Redis 过期批处理）。
     */
    @Modifying
    @Query("update PushEntity p set p.status = :newStatus where p.uid in :uids and p.status = :oldStatus")
    int updateStatusByUidsAndStatus(
            @Param("uids") List<String> uids,
            @Param("oldStatus") String oldStatus,
            @Param("newStatus") String newStatus);

    /**
     * DB 兜底：过期扫码登录（PENDING 且 updatedAt 早于阈值）。
     */
    @Modifying
    @Query("update PushEntity p set p.status = :newStatus where p.status = :oldStatus and p.type = :type and p.updatedAt < :before")
    int expireByTypeBefore(
            @Param("type") String type,
            @Param("before") ZonedDateTime before,
            @Param("oldStatus") String oldStatus,
            @Param("newStatus") String newStatus);

    /**
     * DB 兜底：过期非扫码登录的验证码（PENDING 且 updatedAt 早于阈值）。
     */
    @Modifying
    @Query("update PushEntity p set p.status = :newStatus where p.status = :oldStatus and (p.type is null or p.type <> :type) and p.updatedAt < :before")
    int expireNotTypeBefore(
            @Param("type") String type,
            @Param("before") ZonedDateTime before,
            @Param("oldStatus") String oldStatus,
            @Param("newStatus") String newStatus);
}
