package com.bytedesk.ai.evaluation.dataset;

import com.bytedesk.core.base.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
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
@Table(name = "bytedesk_ai_eval_dataset", indexes = {
        @Index(name = "idx_eval_ds_org_del_upd", columnList = "org_uid,is_deleted,updated_at")
})
public class EvalDatasetEntity extends BaseEntity {

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 1000)
    private String description;
}
