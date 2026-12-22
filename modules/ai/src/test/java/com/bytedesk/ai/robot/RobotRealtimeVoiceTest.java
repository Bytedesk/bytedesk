package com.bytedesk.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * RobotRealtimeVoice 的规范化 / 合并 / 校验语义（规划 §3.5 "机器人读写" 行：
 * 旧客户端遗漏新字段时已保存配置不丢失；显式关闭按约定处理）。
 */
class RobotRealtimeVoiceTest {

    @Test
    void normalizeShouldFillDefaultsForNullObjectAndNullFields() {
        RobotRealtimeVoice fromNull = RobotRealtimeVoice.normalize(null);
        assertFalse(fromNull.getEnabled());
        assertEquals(RobotRealtimeVoice.DEFAULT_MODEL, fromNull.getModel());
        assertEquals(RobotRealtimeVoice.DEFAULT_VOICE, fromNull.getVoice());
        assertEquals(RobotRealtimeVoice.DEFAULT_TURN_DETECTION, fromNull.getTurnDetection());

        RobotRealtimeVoice partial = RobotRealtimeVoice.builder().enabled(null).model(null).voice("").turnDetection("bogus").build();
        RobotRealtimeVoice normalized = RobotRealtimeVoice.normalize(partial);
        assertFalse(normalized.getEnabled());
        assertEquals(RobotRealtimeVoice.DEFAULT_MODEL, normalized.getModel());
        assertEquals(RobotRealtimeVoice.DEFAULT_VOICE, normalized.getVoice());
        assertEquals(RobotRealtimeVoice.DEFAULT_TURN_DETECTION, normalized.getTurnDetection());
    }

    @Test
    void mergeShouldKeepExistingWhenIncomingIsNull() {
        RobotRealtimeVoice existing = RobotRealtimeVoice.builder()
                .enabled(true).model("qwen-audio-3.0-realtime-flash").voice("longanlingxi").turnDetection("smart_turn")
                .build();

        RobotRealtimeVoice merged = RobotRealtimeVoice.merge(existing, null);

        assertTrue(merged.getEnabled());
        assertEquals("qwen-audio-3.0-realtime-flash", merged.getModel());
        assertEquals("longanlingxi", merged.getVoice());
        assertEquals("smart_turn", merged.getTurnDetection());
    }

    @Test
    void mergeShouldKeepExistingForNullSubFieldsAndHonorExplicitDisable() {
        RobotRealtimeVoice existing = RobotRealtimeVoice.builder()
                .enabled(true).model("qwen-audio-3.0-realtime-flash").voice("longanlingxi").turnDetection("smart_turn")
                .build();

        // 子字段全 null → 仅保留原值（enabled 传 null 也保留 true）
        RobotRealtimeVoice kept = RobotRealtimeVoice.merge(existing, RobotRealtimeVoice.builder().build());
        assertTrue(kept.getEnabled());
        assertEquals("longanlingxi", kept.getVoice());
        assertEquals("smart_turn", kept.getTurnDetection());

        // 显式关闭 + 改音色 → enabled=false，音色更新，其余保留
        RobotRealtimeVoice disabled = RobotRealtimeVoice.merge(existing,
                RobotRealtimeVoice.builder().enabled(false).voice("longanqian").build());
        assertFalse(disabled.getEnabled());
        assertEquals("longanqian", disabled.getVoice());
        assertEquals("qwen-audio-3.0-realtime-flash", disabled.getModel());
        assertEquals("smart_turn", disabled.getTurnDetection());
    }

    @Test
    void mergeShouldNormalizeNullExisting() {
        RobotRealtimeVoice merged = RobotRealtimeVoice.merge(null,
                RobotRealtimeVoice.builder().enabled(true).build());

        assertTrue(merged.getEnabled());
        assertEquals(RobotRealtimeVoice.DEFAULT_MODEL, merged.getModel());
        assertEquals(RobotRealtimeVoice.DEFAULT_VOICE, merged.getVoice());
        assertEquals(RobotRealtimeVoice.DEFAULT_TURN_DETECTION, merged.getTurnDetection());
    }

    @Test
    void validateShouldReportDisabledUnsupportedAndOk() {
        assertEquals("realtime voice disabled",
                RobotRealtimeVoice.builder().enabled(false).build().validate());

        assertTrue(RobotRealtimeVoice.builder().enabled(true).model("gpt-4o-realtime").build().validate()
                .startsWith("unsupported realtime model"));
        assertTrue(RobotRealtimeVoice.builder().enabled(true).voice("alloy").build().validate()
                .startsWith("unsupported realtime voice"));

        assertNull(RobotRealtimeVoice.builder().enabled(true).build().validate());
        assertNull(RobotRealtimeVoice.builder().enabled(true)
                .model("qwen-audio-3.0-realtime-flash").voice("longanlufeng").turnDetection("manual").build().validate());
    }

    @Test
    void safeGettersShouldFallBackForNullFields() {
        RobotRealtimeVoice legacy = RobotRealtimeVoice.builder().build();
        legacy.setEnabled(null);
        legacy.setModel(null);
        legacy.setVoice(null);
        legacy.setTurnDetection(null);

        assertFalse(legacy.isEnabledSafe());
        assertEquals(RobotRealtimeVoice.DEFAULT_MODEL, legacy.getModelSafe());
        assertEquals(RobotRealtimeVoice.DEFAULT_VOICE, legacy.getVoiceSafe());
        assertEquals(RobotRealtimeVoice.DEFAULT_TURN_DETECTION, legacy.getTurnDetectionSafe());
    }

    @Test
    void llmSafeGetterShouldReturnNormalizedCopyWhenEmbeddedIsNull() {
        RobotLlm llm = RobotLlm.builder().build();
        llm.setRealtimeVoice(null);

        RobotRealtimeVoice safe = llm.getRealtimeVoiceSafe();
        assertFalse(safe.getEnabled());
        assertEquals(RobotRealtimeVoice.DEFAULT_MODEL, safe.getModel());
        // 返回副本，修改不影响实体
        safe.setEnabled(true);
        assertNull(llm.getRealtimeVoice());
    }
}
