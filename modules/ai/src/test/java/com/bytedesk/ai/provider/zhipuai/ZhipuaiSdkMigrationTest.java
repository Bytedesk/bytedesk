package com.bytedesk.ai.provider.zhipuai;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 智谱 SDK 替代守护：确保 {@code zai-sdk}（{@code ai.z.openapi}）不会被重新引入。
 *
 * <p>
 * 2026-12-02 REST 规划 P0–P4：所有智谱调用已改为直连 HTTP，依赖已从 pom 删除。
 * 本测试长期保留，防止 SDK 用法回潮。
 * </p>
 */
class ZhipuaiSdkMigrationTest {

    /** 生产源码目录（含 embedding_settings；企业版工具 / OCR 调用也已在 P2 迁移） */
    private static final List<Path> MAIN_SOURCE_DIRS = List.of(
            Path.of("src/main/java/com/bytedesk/ai/provider/zhipuai"),
            Path.of("src/main/java/com/bytedesk/ai/embedding_settings"));

    private static final List<Path> POM_FILES = List.of(
            Path.of("pom.xml"),
            Path.of("bin/pom.xml"));

    @Test
    void zhipuaiMainSourcesShouldNotReferenceLegacySdk() throws IOException {
        for (Path directory : MAIN_SOURCE_DIRS) {
            try (Stream<Path> paths = Files.walk(directory)) {
                List<String> legacyReferences = paths
                        .filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".java"))
                        .flatMap(this::readLinesSafely)
                        .filter(entry -> isCodeReference(stripPrefix(entry)))
                        .collect(Collectors.toList());

                assertTrue(legacyReferences.isEmpty(), () -> "Legacy SDK references still exist: " + legacyReferences);
            }
        }
    }

    @Test
    void pomsShouldNotDeclareZaiSdk() throws IOException {
        for (Path pom : POM_FILES) {
            assertTrue(Files.exists(pom), () -> "Expected pom not found: " + pom);
            String content = Files.readString(pom);
            assertTrue(!content.contains("<artifactId>zai-sdk</artifactId>") && !content.contains("zai-sdk.version"),
                    () -> "zai-sdk must not be declared in " + pom);
        }
    }

    /** 判断一行是否为可执行的 SDK 引用：import 语句，或非注释行中的全限定类名 */
    private static String stripPrefix(String entry) {
        int sep = entry.indexOf(": ");
        return sep >= 0 ? entry.substring(sep + 2) : entry;
    }

    private static boolean isCodeReference(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
            return false;
        }
        return trimmed.startsWith("import ai.z.openapi.")
                || trimmed.startsWith("import com.zhipu.oapi.")
                || trimmed.matches(".*\\bai\\.z\\.openapi\\.[A-Z]\\w*.*")
                || trimmed.matches(".*\\bcom\\.zhipu\\.oapi\\.[A-Z]\\w*.*");
    }

    private Stream<String> readLinesSafely(Path path) {
        try {
            return Files.readAllLines(path).stream().map(line -> path.getFileName() + ": " + line.trim());
        } catch (IOException exception) {
            throw new RuntimeException("Failed to read " + path, exception);
        }
    }
}
