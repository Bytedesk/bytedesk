package com.bytedesk.ai.evaluation.dataset;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvalDatasetDetailResponse {

    private EvalDatasetResponse dataset;

    private EvalDatasetVersionResponse latestVersion;
}
