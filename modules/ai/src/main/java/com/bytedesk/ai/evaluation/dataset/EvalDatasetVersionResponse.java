package com.bytedesk.ai.evaluation.dataset;

import java.time.ZonedDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvalDatasetVersionResponse {

    private String uid;

    private String datasetUid;

    private int versionNumber;

    private String status;

    private String tasksJson;

    private int taskCount;

    private String contentHash;

    private ZonedDateTime createdAt;
}
