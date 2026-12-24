package com.bytedesk.ai.evaluation.dataset;

import com.bytedesk.core.base.BaseRequest;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class EvalDatasetRequest extends BaseRequest {

    private String name;

    private String description;

    private String datasetUid;

    private String versionUid;

    private String tasksJson;

    /**
     * 预检用：待评测机器人。服务端只信任该 uid 做查询，归属由当前登录组织校验。
     */
    private String robotUid;
}
