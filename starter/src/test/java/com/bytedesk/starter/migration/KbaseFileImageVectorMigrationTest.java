package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/** 规划 §5.1：一张图片在每个向量空间下最多一条任务，由数据库唯一约束保证。 */
class KbaseFileImageVectorMigrationTest {

    @Test
    void uniqueConstraintRejectsSecondTaskForSameImageAndVectorSpace() throws Exception {
        String url = "jdbc:h2:mem:kbase-image-vector-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            migrate(url);
            migrate(url); // repeatable

            insert(connection, "t-1", "up-1", "kb-1", "volcengine|vision|1024|ark-v1");
            insert(connection, "t-2", "up-1", "kb-1", "dashscope|vision|1024|dash-v1");
            insert(connection, "t-3", "up-1", "kb-2", "volcengine|vision|1024|ark-v1");

            assertThrows(Exception.class,
                    () -> insert(connection, "t-4", "up-1", "kb-1", "volcengine|vision|1024|ark-v1"));

            try (PreparedStatement count = connection.prepareStatement(
                    "SELECT COUNT(*) FROM bytedesk_kbase_file_image_vector")) {
                try (var result = count.executeQuery()) {
                    assertTrue(result.next());
                    org.junit.jupiter.api.Assertions.assertEquals(3, result.getInt(1));
                }
            }
        }
    }

    private static void insert(Connection connection, String uid, String uploadUid, String kbUid, String spaceTag)
            throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bytedesk_kbase_file_image_vector (uuid, org_uid, upload_uid, kb_uid, space_tag, status) VALUES (?, ?, ?, ?, ?, ?)")) {
            insert.setString(1, uid);
            insert.setString(2, "org-1");
            insert.setString(3, uploadUid);
            insert.setString(4, kbUid);
            insert.setString(5, spaceTag);
            insert.setString(6, "NEW");
            insert.executeUpdate();
        }
    }

    private void migrate(String url) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase("db/changelog/migration/261218_add_kbase_file_image_vector.xml",
                        resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
