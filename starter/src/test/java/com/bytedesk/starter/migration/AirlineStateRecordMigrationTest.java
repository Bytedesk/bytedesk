package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

class AirlineStateRecordMigrationTest {
    @Test
    void migrationIsRepeatableAndStoresLargeUnicodeState() throws Exception {
        String url = "jdbc:h2:mem:airline-state-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            migrate(url, "261209_add_airline_state_records.xml");
            migrate(url, "261209_add_airline_state_records.xml");
            String state = "航空客服😀".repeat(150);
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO bytedesk_airline_state_record (thread_uid, record_type, item_index, part_index, part_count, state_part) VALUES (?, ?, ?, ?, ?, ?)")) {
                insert.setString(1, "thread-1");
                insert.setString(2, "history");
                insert.setInt(3, 0);
                insert.setInt(5, 2);
                insert.setString(6, state);
                for (int index = 0; index < 2; index++) {
                    insert.setInt(4, index);
                    insert.executeUpdate();
                }
            }
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT state_part FROM bytedesk_airline_state_record WHERE thread_uid = ? ORDER BY part_index")) {
                select.setString(1, "thread-1");
                try (ResultSet result = select.executeQuery()) {
                    for (int index = 0; index < 2; index++) {
                        assertTrue(result.next());
                        assertEquals(state, result.getString(1));
                    }
                }
            }
        }
    }

    private void migrate(String url, String changelog) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase("db/changelog/migration/" + changelog,
                        resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
