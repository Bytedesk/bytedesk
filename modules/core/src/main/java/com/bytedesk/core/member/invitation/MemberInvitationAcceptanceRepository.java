package com.bytedesk.core.member.invitation;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberInvitationAcceptanceRepository
        extends JpaRepository<MemberInvitationAcceptanceEntity, Long> {

    Optional<MemberInvitationAcceptanceEntity> findByInvitationUidAndAcceptedUserUid(String invitationUid,
            String acceptedUserUid);

    boolean existsByInvitationUidAndAcceptedUserUid(String invitationUid, String acceptedUserUid);

    long countByInvitationUid(String invitationUid);

}
