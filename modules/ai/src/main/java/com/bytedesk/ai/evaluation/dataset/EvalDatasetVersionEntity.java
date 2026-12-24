package com.bytedesk.ai.evaluation.dataset;

import com.bytedesk.core.base.BaseEntity;
import com.bytedesk.core.constant.TypeConsts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Entity
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Table(name = "bytedesk_ai_eval_dataset_ver", uniqueConstraints = {
        @UniqueConstraint(name = "uk_eval_ds_ver_org_num", columnNames = { "org_uid", "dataset_uid",
                "version_number" })
})
public class EvalDatasetVersionEntity extends BaseEntity {

    @Column(nullable = false, length = 64)
    private String datasetUid;

    @Column(nullable = false)
    private int versionNumber;

    @Builder.Default
    @Column(nullable = false, length = 32)
    private String status = EvalDatasetVersionStatusEnum.DRAFT.name();

    // 不用 @Lob：PostgreSQL 上 @Lob String 会映射为 oid，与 Liquibase clob 生成的 text 列不一致，
    // 导致 ddl-auto=update 启动时尝试 ALTER COLUMN ... TYPE oid 而失败。沿用仓库约定 columnDefinition=TEXT。
    @Column(nullable = false, columnDefinition = TypeConsts.COLUMN_TYPE_TEXT)
    private String tasksJson;

    @Builder.Default
    @Column(nullable = false)
    private int taskCount = 0;

    @Column(length = 64)
    private String contentHash;
}
