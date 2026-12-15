package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

class RetailSnapshotMigrationTest {

    private static final String CHANGELOG =
            "db/changelog/migration/261210_drop_retail_snapshot_legacy_fk.xml";

    @Test
    void legacySnapshotSurvivesThreadMigration() throws Exception {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bytedesk_retail_thread (thread_uid VARCHAR(64) PRIMARY KEY)");
            statement.execute("CREATE TABLE bytedesk_retail_snapshot (thread_uid VARCHAR(64) PRIMARY KEY, state_data VARCHAR(255), "
                    + "CONSTRAINT fk_shopping_snapshot_thread FOREIGN KEY (thread_uid) REFERENCES bytedesk_retail_thread(thread_uid))");
            statement.execute("INSERT INTO bytedesk_retail_thread VALUES ('old')");
            statement.execute("INSERT INTO bytedesk_retail_snapshot VALUES ('old', 'preserved')");
            assertThrows(SQLException.class,
                    () -> statement.execute("DELETE FROM bytedesk_retail_thread WHERE thread_uid='old'"));

            migrate(connection);
            migrate(connection);
            statement.execute("DELETE FROM bytedesk_retail_thread WHERE thread_uid='old'");
            statement.execute("INSERT INTO bytedesk_retail_snapshot VALUES ('new', 'new state')");
            try (ResultSet result = statement.executeQuery(
                    "SELECT state_data FROM bytedesk_retail_snapshot WHERE thread_uid='old'")) {
                assertTrue(result.next());
                assertEquals("preserved", result.getString(1));
            }
        }
    }

    @Test
    void freshDatabaseNeedsNoLegacyConstraint() throws Exception {
        try (Connection connection = open()) {
            migrate(connection);
            migrate(connection);
        }
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:mem:retail-fk-" + UUID.randomUUID(), "sa", "");
    }

    private void migrate(Connection connection) throws Exception {
        try (Connection migrationConnection = DriverManager.getConnection(connection.getMetaData().getURL(), "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase(CHANGELOG, resources, new JdbcConnection(migrationConnection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
