package com.bytedesk.ai.provider.deepseek;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * {@link DeepseekUrlUtils} 单元测试：覆盖默认地址、尾斜杠清理、误填版本段剥离与路径拼接。
 */
class DeepseekUrlUtilsTest {

    // ────────────────────────────── default ──────────────────────────────

    @Test
    void normalizeShouldDefaultToOfficialBaseUrl() {
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl(null));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl(""));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("   "));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("/"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("///"));
    }

    // ────────────────────────────── trimming ──────────────────────────────

    @Test
    void normalizeShouldTrimWhitespaceAndTrailingSlashes() {
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("  https://api.deepseek.com/  "));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com//"));
        assertEquals("https://proxy.example.com/deepseek",
                DeepseekUrlUtils.normalizeBaseUrl("https://proxy.example.com/deepseek/"));
    }

    // ────────────────────────────── strip version segments ──────────────────────────────

    @Test
    void normalizeShouldStripMistakenVersionSegments() {
        // 用户常从 Spring AI / OpenAI SDK 文档复制 base_url，会带上 /v1
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/v1"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/v1/"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/beta"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/anthropic"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/anthropic/v1"));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.normalizeBaseUrl("https://api.deepseek.com/beta/v1/"));
    }

    @Test
    void normalizeShouldKeepCustomProxyPathAndScheme() {
        // 自定义代理路径不能被误伤；"://v1" 这类 scheme 尾段也不应被剥离
        assertEquals("https://proxy.example.com/v1x", DeepseekUrlUtils.normalizeBaseUrl("https://proxy.example.com/v1x"));
        assertEquals("https://proxy.example.com/api/deepseek",
                DeepseekUrlUtils.normalizeBaseUrl("https://proxy.example.com/api/deepseek/"));
        assertEquals("http://127.0.0.1:8080", DeepseekUrlUtils.normalizeBaseUrl("http://127.0.0.1:8080/v1/"));
    }

    // ────────────────────────────── join ──────────────────────────────

    @Test
    void joinShouldAppendPathsWithLeadingSlash() {
        assertEquals("https://api.deepseek.com/files", DeepseekUrlUtils.join("https://api.deepseek.com", "/files"));
        assertEquals("https://api.deepseek.com/v1/tools/search",
                DeepseekUrlUtils.join("https://api.deepseek.com/", "/v1/tools/search"));
        assertEquals("https://api.deepseek.com/v1/tools/search",
                DeepseekUrlUtils.join("https://api.deepseek.com", "v1/tools/search"));
    }

    @Test
    void joinShouldNormalizeBaseUrlFirst() {
        // 误填 /v1 的 baseUrl 不能与 /v1/tools/* 拼成 /v1/v1/tools/*
        assertEquals("https://api.deepseek.com/v1/tools/tts",
                DeepseekUrlUtils.join("https://api.deepseek.com/v1", "/v1/tools/tts"));
        assertEquals("https://api.deepseek.com/beta/completions",
                DeepseekUrlUtils.join("https://api.deepseek.com/beta/", "/beta/completions"));
    }

    @Test
    void joinShouldReturnBaseWhenPathEmpty() {
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.join("https://api.deepseek.com", null));
        assertEquals("https://api.deepseek.com", DeepseekUrlUtils.join("https://api.deepseek.com", ""));
    }
}
