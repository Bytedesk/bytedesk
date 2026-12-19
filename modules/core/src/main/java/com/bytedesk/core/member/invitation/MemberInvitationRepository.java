package com.bytedesk.core.member.invitation;

import java.time.ZonedDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface MemberInvitationRepository
        extends JpaRepository<MemberInvitationEntity, Long>, JpaSpecificationExecutor<MemberInvitationEntity> {

    Optional<MemberInvitationEntity> findByUid(String uid);

    Optional<MemberInvitationEntity> findByTokenHash(String tokenHash);

    /**
     * 接受邀请时对邀请行加悲观写锁，串行化同一邀请的并发接受。
     * 用 JPQL 显式查询而非派生查询：派生查询 + @Lock 会走 EntityManager.find 路径，
     * 无法保证 detached 实体在锁内刷新。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from MemberInvitationEntity i where i.tokenHash = :tokenHash")
    Optional<MemberInvitationEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    int countByOrgUidAndStatusAndDeletedFalse(String orgUid, String status);

    /** 同组织同邮箱是否已存在指定类型/状态的邀请（邮箱大小写不敏感） */
    int countByOrgUidAndEmailIgnoreCaseAndInviteTypeAndStatusAndDeletedFalse(String orgUid, String email,
            String inviteType, String status);

    long deleteByOrgUid(String orgUid);

    @Query("select i from MemberInvitationEntity i where i.status = :status and i.expiresAt <= :now and i.deleted = false")
    Iterable<MemberInvitationEntity> findAllExpired(@Param("status") String status, @Param("now") ZonedDateTime now);

}
