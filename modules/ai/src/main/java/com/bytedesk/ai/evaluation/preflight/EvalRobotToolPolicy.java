package com.bytedesk.ai.evaluation.preflight;

/**
 * 评测运行前的机器人工具归属校验 SPI。
 *
 * <p>工具注册表治理位于 enterprise/ai；社区版无实现 bean 时，预检必须按
 * “无法证明安全”处理（fail-closed），而不是把未知工具视为可用。</p>
 *
 * <p>实现须只做只读判定，不得加载或执行工具回调。</p>
 */
public interface EvalRobotToolPolicy {

    /**
     * 判定机器人请求的某个运行时工具名在指定组织下是否可用。
     *
     * @param runtimeToolName 机器人配置中的工具名（已去除首尾空白）
     * @param orgUid 机器人所属组织
     * @return 工具判定结果，永不为 null
     */
    ToolVerdict evaluate(String runtimeToolName, String orgUid);

    /**
     * 单个工具的判定结果。
     *
     * @param name 运行时工具名
     * @param status REGISTERED / DISABLED / UNREGISTERED
     * @param reason 供前端展示的说明
     */
    record ToolVerdict(String name, String status, String reason) {

        public static final String STATUS_REGISTERED = "REGISTERED";
        public static final String STATUS_DISABLED = "DISABLED";
        public static final String STATUS_UNREGISTERED = "UNREGISTERED";

        public static ToolVerdict registered(String name, boolean enabled) {
            return enabled
                    ? new ToolVerdict(name, STATUS_REGISTERED, "Tool is registered and enabled")
                    : new ToolVerdict(name, STATUS_DISABLED, "Tool is registered but disabled by the registry");
        }

        public static ToolVerdict unregistered(String name) {
            return new ToolVerdict(name, STATUS_UNREGISTERED, "Tool is not registered in this organization");
        }
    }
}
