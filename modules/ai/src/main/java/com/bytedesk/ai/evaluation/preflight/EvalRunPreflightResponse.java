package com.bytedesk.ai.evaluation.preflight;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 评测运行前预检结果。预检是只读快照，不调用模型、不执行工具；
 * {@code runnable=false} 时必须列出全部阻断原因。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvalRunPreflightResponse {

    private String datasetUid;

    private String versionUid;

    private int versionNumber;

    private String contentHash;

    private int taskCount;

    private boolean runnable;

    @Builder.Default
    private List<Blocker> blockers = new ArrayList<>();

    private RobotSnapshot robotSnapshot;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Blocker {

        private String code;

        private String message;

        private String subject;
    }

    /**
     * 机器人配置快照：仅暴露评测需要展示的配置标识，不包含提示词全文、API Key 等敏感字段。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RobotSnapshot {

        private String uid;

        private String name;

        private String nickname;

        private String orgUid;

        private String type;

        private boolean llmEnabled;

        private boolean searchEnabled;

        private String textProvider;

        private String textModel;

        private boolean kbEnabled;

        private boolean kbSourceEnabled;

        private String kbUid;

        private boolean toolsEnabled;

        @Builder.Default
        private List<ToolSnapshot> tools = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolSnapshot {

        private String name;

        private String status;

        private String reason;
    }
}
