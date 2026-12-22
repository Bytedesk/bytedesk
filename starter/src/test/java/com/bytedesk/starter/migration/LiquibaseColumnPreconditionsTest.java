package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

class LiquibaseColumnPreconditionsTest {

    @Test
    void assistantRunMigrationAddsOnlyMissingColumns() throws Exception {
        String url = databaseUrl("assistant-columns");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_ai_assistant_run "
                    + "(config_uid VARCHAR(64), config_revision INT)");
        }

        migrate(url, "db/changelog/migration/261031_add_assistant_config_table.xml");
        verifyOldChecksum(url, "db/changelog/migration/261031_add_assistant_config_table.xml",
                "261031-5-add-run-config-snapshot-columns", "copilot",
                "9:d30640bb655bc059fe69c8a3a1e57134");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet columns = connection.getMetaData().getColumns(
                        null, null, "BYTEDESK_AI_ASSISTANT_RUN", null)) {
            Set<String> names = columnNames(columns);
            assertTrue(names.contains("CONFIG_UID"));
            assertTrue(names.contains("CONFIG_REVISION"));
            assertTrue(names.contains("CONFIG_SNAPSHOT"));
        }
    }

    @Test
    void diskFileMigrationAddsMissingColumnAndIndexWithoutDuplicateColumnFailure() throws Exception {
        String url = databaseUrl("disk-columns");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_disk_file (content_md5 VARCHAR(64))");
        }

        migrate(url, "db/changelog/migration/261118_add_disk_phase2_tables.xml");
        verifyOldChecksum(url, "db/changelog/migration/261118_add_disk_phase2_tables.xml",
                "261118-54-add-disk-file-md5-columns", "copilot",
                "9:5aea72b389d4766c8d7bbc5b272386ca");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet columns = connection.getMetaData().getColumns(
                        null, null, "BYTEDESK_DISK_FILE", null)) {
            Set<String> names = columnNames(columns);
            assertTrue(names.contains("CONTENT_MD5"));
            assertTrue(names.contains("LAST_ACCESS_AT"));
        }
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet indexes = connection.getMetaData().getIndexInfo(
                        null, null, "BYTEDESK_DISK_FILE", false, false)) {
            boolean found = false;
            while (indexes.next()) {
                if ("IDX_DISK_FILE_MD5".equalsIgnoreCase(indexes.getString("INDEX_NAME"))) {
                    found = true;
                }
            }
            assertTrue(found, "The guarded MD5 index should be created when missing");
        }
    }

    @Test
    void embeddingModeMigrationSkipsWhenSettingsTableDoesNotExist() throws Exception {
        String url = databaseUrl("embedding-mode-no-table");

        migrate(url, "db/changelog/migration/261217_add_embedding_mode.xml");
        verifyOldChecksum(url, "db/changelog/migration/261217_add_embedding_mode.xml",
                "261217-add-embedding-mode", "bytedesk",
                "9:2536dc202f20bdaca12df241b3cffa49");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet tables = connection.getMetaData().getTables(
                        null, null, "BYTEDESK_CORE_EMBEDDING_SETTINGS", null)) {
            assertFalse(tables.next(), "A missing settings table should not be created by an add-column migration");
        }
    }

    @Test
    void logisticsMigrationAddsMissingColumnsAndIndexesIndependently() throws Exception {
        String url = databaseUrl("logistics-columns");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_core_logistics (order_uid VARCHAR(128))");
        }

        migrate(url, "db/changelog/migration/261125_add_logistics_order_columns.xml");
        verifyOldChecksum(url, "db/changelog/migration/261125_add_logistics_order_columns.xml",
                "261125-10-logistics-order-columns", "copilot",
                "9:af9f6b08deabd9f361752c44b4b1e323");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet columns = connection.getMetaData().getColumns(
                        null, null, "BYTEDESK_CORE_LOGISTICS", null)) {
            Set<String> names = columnNames(columns);
            assertTrue(names.contains("ORDER_UID"));
            assertTrue(names.contains("VISITOR_UID"));
            assertTrue(names.contains("LOGISTICS_EVENTS"));
            assertTrue(names.contains("ESTIMATED_DELIVERY_TIME"));
        }
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet indexes = connection.getMetaData().getIndexInfo(
                        null, null, "BYTEDESK_CORE_LOGISTICS", false, false)) {
            Set<String> names = indexNames(indexes);
            assertTrue(names.contains("IDX_LOGISTICS_ORDER"));
            assertTrue(names.contains("IDX_LOGISTICS_VISITOR"));
        }
    }

    @Test
    void appointmentMigrationAddsMissingColumnsAndIndexesIndependently() throws Exception {
        String url = databaseUrl("appointment-columns");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_call_appointment (appointment_status VARCHAR(32))");
        }

        migrate(url, "db/changelog/migration/261126_add_call_appointment_columns.xml");
        verifyOldChecksum(url, "db/changelog/migration/261126_add_call_appointment_columns.xml",
                "261126-10-appointment-reservation-columns", "copilot",
                "9:177b58a5f1df66c4bac352bd596809e1");
        verifyOldChecksum(url, "db/changelog/migration/261126_add_call_appointment_columns.xml",
                "261126-20-appointment-backfill-defaults", "copilot",
                "9:4ca5b974b6b42657c27ae75cc9b76df5");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet columns = connection.getMetaData().getColumns(
                        null, null, "BYTEDESK_CALL_APPOINTMENT", null)) {
            Set<String> names = columnNames(columns);
            assertTrue(names.contains("APPOINTMENT_STATUS"));
            assertTrue(names.contains("APPOINTMENT_SOURCE"));
            assertTrue(names.contains("RESERVATION_DATE"));
            assertTrue(names.contains("CANCEL_REASON"));
        }
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ResultSet indexes = connection.getMetaData().getIndexInfo(
                        null, null, "BYTEDESK_CALL_APPOINTMENT", false, false)) {
            Set<String> names = indexNames(indexes);
            assertTrue(names.contains("IDX_APPOINTMENT_RESTAURANT_DATE"));
            assertTrue(names.contains("IDX_APPOINTMENT_MOBILE"));
            assertTrue(names.contains("IDX_APPOINTMENT_CALL"));
        }
    }

    @Test
    void restaurantSettingsMigrationAddsMissingColumnAndBackfillsIndependently() throws Exception {
        String url = databaseUrl("restaurant-settings-columns");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_call_extension_settings (business_scene VARCHAR(32))");
            statement.execute("INSERT INTO bytedesk_call_extension_settings (business_scene) VALUES (NULL)");
        }

        migrate(url, "db/changelog/migration/261126_add_call_restaurant_tables.xml");
        verifyOldChecksum(url, "db/changelog/migration/261126_add_call_restaurant_tables.xml",
                "261126-90-extension-settings-restaurant-columns", "copilot",
                "9:4af53e527c0954c327296b793d46e897");

        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement();
                ResultSet columns = connection.getMetaData().getColumns(
                        null, null, "BYTEDESK_CALL_EXTENSION_SETTINGS", null)) {
            Set<String> names = columnNames(columns);
            assertTrue(names.contains("BUSINESS_SCENE"));
            assertTrue(names.contains("RESTAURANT_UID"));
            try (ResultSet result = statement.executeQuery(
                    "SELECT business_scene FROM bytedesk_call_extension_settings")) {
                assertTrue(result.next());
                assertTrue("GENERAL".equals(result.getString("business_scene")));
            }
        }
    }

    private String databaseUrl(String name) {
        return "jdbc:h2:mem:" + name + "-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
    }

    private void migrate(String url, String changelog) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase(changelog, resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }

    private void verifyOldChecksum(String url, String changelog, String changeSetId, String author, String checksum)
            throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                var statement = connection.prepareStatement(
                        "UPDATE DATABASECHANGELOG SET MD5SUM = ? WHERE ID = ? AND AUTHOR = ?")) {
            statement.setString(1, checksum);
            statement.setString(2, changeSetId);
            statement.setString(3, author);
            assertEquals(1, statement.executeUpdate(), "Expected an existing Liquibase history row");
        }
        migrate(url, changelog);
    }

    private Set<String> columnNames(ResultSet columns) throws Exception {
        Set<String> names = new HashSet<>();
        while (columns.next()) {
            names.add(columns.getString("COLUMN_NAME").toUpperCase(java.util.Locale.ROOT));
        }
        return names;
    }

    private Set<String> indexNames(ResultSet indexes) throws Exception {
        Set<String> names = new HashSet<>();
        while (indexes.next()) {
            String name = indexes.getString("INDEX_NAME");
            if (name != null) {
                names.add(name.toUpperCase(java.util.Locale.ROOT));
            }
        }
        return names;
    }
}
