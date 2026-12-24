package com.bytedesk.ai.evaluation.dataset;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface EvalDatasetVersionRepository extends JpaRepository<EvalDatasetVersionEntity, Long> {

    List<EvalDatasetVersionEntity> findByDatasetUidAndOrgUidAndDeletedFalseOrderByVersionNumberDesc(
            String datasetUid, String orgUid);

    Optional<EvalDatasetVersionEntity> findByUidAndOrgUidAndDeletedFalse(String uid, String orgUid);

    List<EvalDatasetVersionEntity> findByDatasetUidAndOrgUidAndDeletedFalse(String datasetUid, String orgUid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from EvalDatasetVersionEntity v where v.uid = :uid and v.orgUid = :orgUid "
            + "and v.deleted = false")
    Optional<EvalDatasetVersionEntity> lockByUidAndOrgUidAndNotDeleted(@Param("uid") String uid,
            @Param("orgUid") String orgUid);
}
