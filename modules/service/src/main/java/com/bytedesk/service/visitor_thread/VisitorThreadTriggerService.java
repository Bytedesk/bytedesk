package com.bytedesk.service.visitor_thread;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.RobotRestService;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.message.utils.MessageUtils;
import com.bytedesk.core.thread.ActiveThreadCache;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.thread.enums.ThreadTypeEnum;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.kbase.settings_trigger.TriggerSettingsEntity;
import com.bytedesk.kbase.trigger.TriggerEntity;
import com.bytedesk.kbase.trigger.TriggerKeyConsts;
import com.bytedesk.kbase.trigger.config.TriggerConfigRegistry;
import com.bytedesk.kbase.trigger.config.VisitorNoResponseProactiveMessageConfig;
import com.bytedesk.service.agent.AgentEntity;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.agent_settings.AgentSettingsEntity;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRestService;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsEntity;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class VisitorThreadTriggerService {

    private final VisitorThreadService visitorThreadService;

    private final WorkgroupRestService workgroupRestService;

    private final AgentRestService agentRestService;

    private final RobotRestService robotRestService;

    private final IMessageSendService messageSendService;

    private final ThreadRestService threadRestService;

    public void processProactiveTrigger(ThreadEntity thread) {
        handleProactiveTrigger(thread);
    }

    public void processProactiveTriggerFromCache(ActiveThreadCache cache) {
        handleProactiveTriggerFromCache(cache);
    }

    /**
     * 批量处理主动触发消息（供 Quartz 每分钟任务使用）。
     *
     * 同一轮扫描内，大量会话往往归属于同一个工作组/客服/机器人（默认工作组、默认机器人尤其明显）。
     * 若逐个会话分别 findByUid，会为每个会话重复加载整棵 settings 关联树，产生数千条 SQL。
     * 这里按 uid 做本轮扫描内的 memoize：每个不同的工作组/客服/机器人只加载并解析一次。
     */
    public void processProactiveTriggersFromCache(Iterable<ActiveThreadCache> caches) {
        if (caches == null) {
            return;
        }
        TriggerConfigResolver workgroupResolver = new TriggerConfigResolver(workgroupRestService::findByUid);
        TriggerConfigResolver agentResolver = new TriggerConfigResolver(agentRestService::findByUid);
        TriggerConfigResolver robotResolver = new TriggerConfigResolver(robotRestService::findByUid);

        for (ActiveThreadCache cache : caches) {
            if (cache == null || !StringUtils.hasText(cache.getUid())) {
                continue;
            }
            try {
                handleProactiveTriggerFromCache(cache, workgroupResolver, agentResolver, robotResolver);
            } catch (Exception e) {
                // 单个会话处理失败不影响其他会话
                log.warn("Failed to process proactive trigger for thread uid: {}", cache.getUid(), e);
            }
        }
    }

    /**
     * 本轮扫描内的触发配置解析缓存：同一 uid 只查库一次，并记录"无配置"以避免重复解析。
     */
    final class TriggerConfigResolver {

        private final Function<String, Optional<?>> finder;

        private final Map<String, Optional<NoResponseProactiveTriggerConfig>> resolved = new HashMap<>();

        private final Map<String, Object> entities = new HashMap<>();

        TriggerConfigResolver(Function<String, Optional<?>> finder) {
            this.finder = finder;
        }

        /**
         * 返回实体（若存在），同一 uid 仅查库一次。
         */
        @SuppressWarnings("unchecked")
        <T> Optional<T> find(String uid) {
            if (!StringUtils.hasText(uid)) {
                return Optional.empty();
            }
            Object cached = entities.get(uid);
            if (cached != null) {
                return Optional.of((T) cached);
            }
            if (resolved.containsKey(uid)) {
                // 已查过且不存在
                return Optional.empty();
            }
            Optional<?> found = finder.apply(uid);
            found.ifPresent(entity -> entities.put(uid, entity));
            if (found.isEmpty()) {
                resolved.put(uid, Optional.empty());
            }
            return found.map(entity -> (T) entity);
        }

        /**
         * 解析触发配置，同一 settings 路径只解析一次；返回 empty 表示未启用主动触发。
         */
        Optional<NoResponseProactiveTriggerConfig> resolve(String settingsKey, Object settingsEntity,
                Function<Object, TriggerSettingsEntity> triggerSettingsAccessor) {
            Optional<NoResponseProactiveTriggerConfig> cached = resolved.get(settingsKey);
            if (cached != null) {
                return cached;
            }
            Optional<NoResponseProactiveTriggerConfig> config = Optional.empty();
            if (settingsEntity != null) {
                TriggerSettingsEntity triggerSettings = triggerSettingsAccessor.apply(settingsEntity);
                if (triggerSettings != null) {
                    config = resolveNoResponseProactiveTriggerConfig(triggerSettings);
                }
            }
            resolved.put(settingsKey, config);
            return config;
        }
    }

    /**
     * 处理主动触发消息
     */
    private void handleProactiveTrigger(ThreadEntity thread) {
        String topic = thread.getTopic();

        if (ThreadTypeEnum.WORKGROUP.name().equals(thread.getType())) {
            handleWorkgroupProactiveTrigger(thread, topic);
        } else if (ThreadTypeEnum.AGENT.name().equals(thread.getType())) {
            handleAgentProactiveTrigger(thread, topic);
        } else if (ThreadTypeEnum.ROBOT.name().equals(thread.getType())) {
            handleRobotProactiveTrigger(thread, topic);
        }
    }

    /**
     * 使用缓存数据处理主动触发消息
     * 根据类型从缓存中判断是否需要触发，仅在需要时才查询数据库获取完整信息
     */
    private void handleProactiveTriggerFromCache(ActiveThreadCache cache) {
        handleProactiveTriggerFromCache(cache,
                new TriggerConfigResolver(workgroupRestService::findByUid),
                new TriggerConfigResolver(agentRestService::findByUid),
                new TriggerConfigResolver(robotRestService::findByUid));
    }

    private void handleProactiveTriggerFromCache(ActiveThreadCache cache, TriggerConfigResolver workgroupResolver,
            TriggerConfigResolver agentResolver, TriggerConfigResolver robotResolver) {
        String topic = cache.getTopic();
        String type = cache.getType();

        if (ThreadTypeEnum.WORKGROUP.name().equals(type)) {
            handleWorkgroupProactiveTriggerFromCache(cache, topic, workgroupResolver);
        } else if (ThreadTypeEnum.AGENT.name().equals(type)) {
            handleAgentProactiveTriggerFromCache(cache, topic, agentResolver);
        } else if (ThreadTypeEnum.ROBOT.name().equals(type)) {
            handleRobotProactiveTriggerFromCache(cache, topic, robotResolver);
        }
    }

    /**
     * 处理工作组主动触发（使用缓存）
     */
    private void handleWorkgroupProactiveTriggerFromCache(ActiveThreadCache cache, String topic,
            TriggerConfigResolver resolver) {
        String workgroupUid = TopicUtils.getWorkgroupUidFromThreadTopic(topic);
        Optional<WorkgroupEntity> workgroupOptional = resolver.find(workgroupUid);

        if (workgroupOptional.isPresent()) {
            WorkgroupEntity workgroup = workgroupOptional.get();
            Optional<NoResponseProactiveTriggerConfig> configOpt = resolver.resolve(
                    "workgroup:" + workgroupUid, workgroup.getSettings(), s -> ((WorkgroupSettingsEntity) s).getTriggerSettings());
            if (configOpt.isEmpty()) {
                return;
            }
            NoResponseProactiveTriggerConfig config = configOpt.get();

            if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(cache.getUid(), config.timeoutSeconds(), config.maxTriggerCount())) {
                return;
            }

            threadRestService.findByUid(cache.getUid()).ifPresent(thread -> {
                    log.info("visitor_thread quartz one min event thread: {} trigger workgroup proactive message",
                            thread.getUid());
                    String message = config.message();
                    MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                    messageSendService.sendProtobufMessage(messageProtobuf);
                });
        }
    }

    /**
     * 处理客服主动触发（使用缓存）
     */
    private void handleAgentProactiveTriggerFromCache(ActiveThreadCache cache, String topic,
            TriggerConfigResolver resolver) {
        String agentUid = TopicUtils.getAgentUidFromThreadTopic(topic);
        Optional<AgentEntity> agentOptional = resolver.find(agentUid);

        if (agentOptional.isPresent()) {
            AgentEntity agent = agentOptional.get();
            Optional<NoResponseProactiveTriggerConfig> configOpt = resolver.resolve(
                    "agent:" + agentUid, agent.getSettings(), s -> ((AgentSettingsEntity) s).getTriggerSettings());
            if (configOpt.isEmpty()) {
                return;
            }
            NoResponseProactiveTriggerConfig config = configOpt.get();

            if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(cache.getUid(), config.timeoutSeconds(), config.maxTriggerCount())) {
                return;
            }

            threadRestService.findByUid(cache.getUid()).ifPresent(thread -> {
                log.info("visitor_thread quartz one min event thread: {} trigger agent proactive message",
                        thread.getUid());
                String message = config.message();
                MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                messageSendService.sendProtobufMessage(messageProtobuf);
            });
        }
    }

    /**
     * 处理机器人主动触发（使用缓存）
     */
    private void handleRobotProactiveTriggerFromCache(ActiveThreadCache cache, String topic,
            TriggerConfigResolver resolver) {
        String robotUid = TopicUtils.getRobotUidFromThreadTopic(topic);
        Optional<RobotEntity> robotOptional = resolver.find(robotUid);

        if (robotOptional.isPresent()) {
            RobotEntity robot = robotOptional.get();
            Optional<NoResponseProactiveTriggerConfig> configOpt = resolver.resolve(
                    "robot:" + robotUid, robot.getSettings(), s -> ((RobotSettingsEntity) s).getTriggerSettings());
            if (configOpt.isEmpty()) {
                return;
            }
            NoResponseProactiveTriggerConfig config = configOpt.get();

            if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(cache.getUid(), config.timeoutSeconds(), config.maxTriggerCount())) {
                return;
            }

            threadRestService.findByUid(cache.getUid()).ifPresent(thread -> {
                log.info("visitor_thread quartz one min event thread: {} trigger robot proactive message",
                        thread.getUid());
                String message = config.message();
                MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                messageSendService.sendProtobufMessage(messageProtobuf);
            });
        }
    }

    /**
     * 处理工作组主动触发
     */
    private void handleWorkgroupProactiveTrigger(ThreadEntity thread, String topic) {
        String workgroupUid = TopicUtils.getWorkgroupUidFromThreadTopic(topic);
        Optional<WorkgroupEntity> workgroupOptional = workgroupRestService.findByUid(workgroupUid);

        if (workgroupOptional.isPresent()) {
            WorkgroupEntity workgroup = workgroupOptional.get();
            if (workgroup.getSettings() != null && workgroup.getSettings().getTriggerSettings() != null) {
                var triggerSettings = workgroup.getSettings().getTriggerSettings();
                Optional<NoResponseProactiveTriggerConfig> configOpt = resolveNoResponseProactiveTriggerConfig(
                        triggerSettings);
                if (configOpt.isEmpty()) {
                    return;
                }
                NoResponseProactiveTriggerConfig config = configOpt.get();

                if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(thread.getUid(),
                        config.timeoutSeconds(), config.maxTriggerCount())) {
                    return;
                }

                log.info("visitor_thread quartz one min event thread: {} trigger workgroup proactive message",
                        thread.getUid());
                String message = config.message();
                MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                messageSendService.sendProtobufMessage(messageProtobuf);
            }
        }
    }

    /**
     * 处理客服主动触发
     */
    private void handleAgentProactiveTrigger(ThreadEntity thread, String topic) {
        String agentUid = TopicUtils.getAgentUidFromThreadTopic(topic);
        Optional<AgentEntity> agentOptional = agentRestService.findByUid(agentUid);

        if (agentOptional.isPresent()) {
            AgentEntity agent = agentOptional.get();
            if (agent.getSettings() != null && agent.getSettings().getTriggerSettings() != null) {
                var triggerSettings = agent.getSettings().getTriggerSettings();
                Optional<NoResponseProactiveTriggerConfig> configOpt = resolveNoResponseProactiveTriggerConfig(
                        triggerSettings);
                if (configOpt.isEmpty()) {
                    return;
                }
                NoResponseProactiveTriggerConfig config = configOpt.get();

                if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(thread.getUid(),
                        config.timeoutSeconds(), config.maxTriggerCount())) {
                    return;
                }

                log.info("visitor_thread quartz one min event thread: {} trigger agent proactive message",
                        thread.getUid());
                String message = config.message();
                MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                messageSendService.sendProtobufMessage(messageProtobuf);
            }
        }
    }

    /**
     * 处理机器人主动触发
     */
    private void handleRobotProactiveTrigger(ThreadEntity thread, String topic) {
        String robotUid = TopicUtils.getRobotUidFromThreadTopic(topic);
        Optional<RobotEntity> robotOptional = robotRestService.findByUid(robotUid);

        if (robotOptional.isPresent()) {
            RobotEntity robot = robotOptional.get();
            if (robot.getSettings() != null && robot.getSettings().getTriggerSettings() != null) {
                var triggerSettings = robot.getSettings().getTriggerSettings();
                Optional<NoResponseProactiveTriggerConfig> configOpt = resolveNoResponseProactiveTriggerConfig(
                        triggerSettings);
                if (configOpt.isEmpty()) {
                    return;
                }
                NoResponseProactiveTriggerConfig config = configOpt.get();

                if (!visitorThreadService.consumeVisitorNoResponseTriggerPermit(thread.getUid(),
                        config.timeoutSeconds(), config.maxTriggerCount())) {
                    return;
                }

                log.info("visitor_thread quartz one min event thread: {} trigger robot proactive message",
                        thread.getUid());
                String message = config.message();
                MessageProtobuf messageProtobuf = MessageUtils.createSystemMessage(thread, message);
                messageSendService.sendProtobufMessage(messageProtobuf);
            }
        }
    }

    private record NoResponseProactiveTriggerConfig(int timeoutSeconds, String message, Integer maxTriggerCount) {
    }

    private Optional<NoResponseProactiveTriggerConfig> resolveNoResponseProactiveTriggerConfig(
            TriggerSettingsEntity triggerSettings) {
        if (triggerSettings == null || triggerSettings.getTriggers() == null || triggerSettings.getTriggers().isEmpty()) {
            return Optional.empty();
        }

        TriggerEntity trigger = triggerSettings.getTriggers().stream()
                .filter(t -> t != null && TriggerKeyConsts.VISITOR_NO_RESPONSE_PROACTIVE_MESSAGE.equals(t.getTriggerKey()))
                .findFirst()
                .orElse(null);

        if (trigger == null || !Boolean.TRUE.equals(trigger.getEnabled())) {
            return Optional.empty();
        }

        int timeoutSeconds = VisitorNoResponseProactiveMessageConfig.DEFAULT_NO_RESPONSE_TIMEOUT;
        String message = VisitorNoResponseProactiveMessageConfig.DEFAULT_PROACTIVE_MESSAGE;
        Integer maxTriggerCount = trigger.getMaxTriggerCount();

        if (StringUtils.hasText(trigger.getConfig())) {
            Object parsed = TriggerConfigRegistry
                    .parse(trigger.getTriggerKey(), trigger.getConfig())
                    .orElse(null);
            if (parsed instanceof VisitorNoResponseProactiveMessageConfig payload) {
                if (payload.noResponseTimeout != null && payload.noResponseTimeout > 0) {
                    timeoutSeconds = payload.noResponseTimeout;
                }
                if (StringUtils.hasText(payload.proactiveMessage)) {
                    message = payload.proactiveMessage;
                }
                // config JSON 中的 maxTriggerCount 优先级高于实体字段
                if (payload.maxTriggerCount != null && payload.maxTriggerCount > 0) {
                    maxTriggerCount = payload.maxTriggerCount;
                }
            }
        }

        return Optional.of(new NoResponseProactiveTriggerConfig(timeoutSeconds, message, maxTriggerCount));
    }

}
