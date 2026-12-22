package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

class EmbeddingSettingsMultimodalMigrationTest {

    @Test
    void addsFalseActivationFlagAndCanBeAppliedAgain() throws Exception {
        String url = "jdbc:h2:mem:embedding-multimodal-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_core_embedding_settings (uid VARCHAR(64) PRIMARY KEY)");
            statement.execute("INSERT INTO bytedesk_core_embedding_settings (uid) VALUES ('settings-1')");
        }

        migrate(url);
        migrate(url);

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery(
                    "SELECT is_multimodal_active FROM bytedesk_core_embedding_settings WHERE uid = 'settings-1'")) {
                assertTrue(result.next());
                assertFalse(result.getBoolean("is_multimodal_active"));
            }
        }
    }

    @Test
    void skipsWhenSettingsTableDoesNotExist() throws Exception {
        String url = "jdbc:h2:mem:embedding-multimodal-no-table-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";

        migrate(url);

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet tables = connection.getMetaData().getTables(null, null,
                        "BYTEDESK_CORE_EMBEDDING_SETTINGS", null)) {
            assertFalse(tables.next());
        }
    }

    @Test
    void preservesActivationColumnWhenItAlreadyExists() throws Exception {
        String url = "jdbc:h2:mem:embedding-multimodal-existing-column-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_core_embedding_settings "
                    + "(uid VARCHAR(64) PRIMARY KEY, is_multimodal_active BOOLEAN NOT NULL DEFAULT TRUE)");
            statement.execute("INSERT INTO bytedesk_core_embedding_settings (uid) VALUES ('settings-1')");
        }

        migrate(url);

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT is_multimodal_active FROM bytedesk_core_embedding_settings WHERE uid = 'settings-1'")) {
            assertTrue(result.next());
            assertTrue(result.getBoolean("is_multimodal_active"));
        }
    }

    private void migrate(String url) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase("db/changelog/migration/261221_add_multimodal_activation.xml",
                        resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
