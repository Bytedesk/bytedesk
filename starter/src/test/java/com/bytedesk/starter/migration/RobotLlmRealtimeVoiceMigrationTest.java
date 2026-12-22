package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * bytedesk_ai_robot.llm_realtime_* 四列迁移（规划 §3.2 / §5 "存量与迁移"行）。
 * 覆盖：全新库表不存在、存量行回填、重复执行、部分列已存在、升级后新建行不被回填。
 */
class RobotLlmRealtimeVoiceMigrationTest {

    private static final String CHANGELOG = "261221_add_ai_robot_llm_realtime_voice.xml";

    @Test
    void shouldSkipWhenTableDoesNotExistAndNotBreakFreshDatabase() throws Exception {
        // 全新库：Liquibase 先于 Hibernate ddl-auto 执行，表尚不存在 → MARK_RAN，不报错，不留下任何对象
        String url = "jdbc:h2:mem:robot-realtime-fresh-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            migrate(url);
            try (Statement statement = connection.createStatement();
                    ResultSet result = statement.executeQuery(
                            "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = 'BYTEDESK_AI_ROBOT'")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1));
            }
        }
    }

    @Test
    void shouldAddColumnsAndBackfillLegacyRowsAsEnabled() throws Exception {
        // 升级场景：旧表已存在且有存量机器人（无新列） → 加列 + 存量行 enabled=true 保留原入口能力
        String url = "jdbc:h2:mem:robot-realtime-upgrade-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            createLegacyRobotTable(connection);
            insertLegacyRobot(connection, "robot-legacy-1");
            insertLegacyRobot(connection, "robot-legacy-2");

            migrate(url);

            assertEquals(2, countRobots(connection, "is_llm_realtime_enabled = TRUE"));
            assertEquals("qwen-audio-3.0-realtime-plus", stringValue(connection, "robot-legacy-1", "llm_realtime_model"));
            assertEquals("longanqian", stringValue(connection, "robot-legacy-1", "llm_realtime_voice"));
            assertEquals("server_vad", stringValue(connection, "robot-legacy-1", "llm_realtime_turn_detection"));

            // 升级后新建机器人（JPA 写入明确 false）不应被回填：再次执行迁移（幂等）也不改写
            insertRobotWithExplicitFlag(connection, "robot-new-1", false);
            migrate(url);
            assertFalse(booleanValue(connection, "robot-new-1"));
            assertTrue(booleanValue(connection, "robot-legacy-1"));
        }
    }

    @Test
    void shouldNotOverrideExplicitlyDisabledLegacyRowOnRerun() throws Exception {
        // 管理员在首次迁移后显式关闭某机器人 → 回填 changeset 已执行，重复迁移不得覆盖
        String url = "jdbc:h2:mem:robot-realtime-rerun-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            createLegacyRobotTable(connection);
            insertLegacyRobot(connection, "robot-a");
            migrate(url);
            assertTrue(booleanValue(connection, "robot-a"));

            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE bytedesk_ai_robot SET is_llm_realtime_enabled = FALSE WHERE uid = ?")) {
                update.setString(1, "robot-a");
                update.executeUpdate();
            }

            migrate(url);
            assertFalse(booleanValue(connection, "robot-a"));
        }
    }

    @Test
    void shouldAddRemainingColumnsWhenSomeAlreadyExist() throws Exception {
        // 混合版本：部分列已被 ddl-auto 或前次中断加过 → 每列独立 changeset，补齐其余列并回填
        String url = "jdbc:h2:mem:robot-realtime-partial-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            createLegacyRobotTable(connection);
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE bytedesk_ai_robot ADD COLUMN is_llm_realtime_enabled BOOLEAN");
            }
            insertLegacyRobot(connection, "robot-partial");

            migrate(url);

            assertTrue(booleanValue(connection, "robot-partial"));
            assertEquals("longanqian", stringValue(connection, "robot-partial", "llm_realtime_voice"));
            assertEquals("server_vad", stringValue(connection, "robot-partial", "llm_realtime_turn_detection"));
        }
    }

    private void createLegacyRobotTable(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_ai_robot ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                    + "uid VARCHAR(64), "
                    + "nickname VARCHAR(64), "
                    + "llm_text_model VARCHAR(128))");
        }
    }

    private void insertLegacyRobot(Connection connection, String uid) throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bytedesk_ai_robot (uid, nickname, llm_text_model) VALUES (?, ?, ?)")) {
            insert.setString(1, uid);
            insert.setString(2, "legacy");
            insert.setString(3, "qwen-plus");
            insert.executeUpdate();
        }
    }

    private void insertRobotWithExplicitFlag(Connection connection, String uid, boolean enabled) throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bytedesk_ai_robot (uid, nickname, llm_text_model, is_llm_realtime_enabled, "
                        + "llm_realtime_model, llm_realtime_voice, llm_realtime_turn_detection) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            insert.setString(1, uid);
            insert.setString(2, "new");
            insert.setString(3, "qwen-plus");
            insert.setBoolean(4, enabled);
            insert.setString(5, "qwen-audio-3.0-realtime-flash");
            insert.setString(6, "longanlingxi");
            insert.setString(7, "smart_turn");
            insert.executeUpdate();
        }
    }

    private int countRobots(Connection connection, String where) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM bytedesk_ai_robot WHERE " + where)) {
            result.next();
            return result.getInt(1);
        }
    }

    private boolean booleanValue(Connection connection, String uid) throws Exception {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT is_llm_realtime_enabled FROM bytedesk_ai_robot WHERE uid = ?")) {
            select.setString(1, uid);
            try (ResultSet result = select.executeQuery()) {
                assertTrue(result.next());
                return result.getBoolean(1);
            }
        }
    }

    private String stringValue(Connection connection, String uid, String column) throws Exception {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT " + column + " FROM bytedesk_ai_robot WHERE uid = ?")) {
            select.setString(1, uid);
            try (ResultSet result = select.executeQuery()) {
                assertTrue(result.next());
                return result.getString(1);
            }
        }
    }

    private void migrate(String url) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase("db/changelog/migration/" + CHANGELOG,
                        resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
