package com.bytedesk.ai.evaluation.dataset;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface EvalDatasetRepository extends JpaRepository<EvalDatasetEntity, Long> {

    Page<EvalDatasetEntity> findByOrgUidAndDeletedFalse(String orgUid, Pageable pageable);

    Optional<EvalDatasetEntity> findByUidAndOrgUidAndDeletedFalse(String uid, String orgUid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from EvalDatasetEntity d where d.uid = :uid and d.orgUid = :orgUid and d.deleted = false")
    Optional<EvalDatasetEntity> lockByUidAndOrgUidAndNotDeleted(@Param("uid") String uid,
            @Param("orgUid") String orgUid);
}
