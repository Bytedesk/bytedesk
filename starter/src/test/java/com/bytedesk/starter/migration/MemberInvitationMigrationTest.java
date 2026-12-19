package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

/** 规划 §3.1/§3.8：邀请 token_hash 唯一；接受记录 (invitation_uid, accepted_user_uid) 唯一保证幂等。 */
class MemberInvitationMigrationTest {

    @Test
    void invitationTablesEnforceUniquenessAndAreRepeatable() throws Exception {
        String url = "jdbc:h2:mem:team-member-invitation-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            migrate(url, "db/changelog/migration/261218_add_team_member_invitation.xml");
            migrate(url, "db/changelog/migration/261218_add_team_member_invitation.xml"); // repeatable

            insertInvitation(connection, "inv-1", "org-1", "hash-1");
            insertInvitation(connection, "inv-2", "org-1", "hash-2");
            assertThrows(Exception.class, () -> insertInvitation(connection, "inv-3", "org-1", "hash-1"));

            insertAcceptance(connection, "acc-1", "org-1", "inv-1", "user-a");
            insertAcceptance(connection, "acc-2", "org-1", "inv-1", "user-b");
            assertThrows(Exception.class,
                    () -> insertAcceptance(connection, "acc-3", "org-1", "inv-1", "user-a"));

            assertEquals(2, count(connection, "bytedesk_team_member_invitation"));
            assertEquals(2, count(connection, "bytedesk_team_member_invitation_acceptance"));
        }
    }

    @Test
    void masterChangelogIncludesInvitationMigration() throws Exception {
        // 仅验证 master include 已登记且该文件可被 Liquibase 解析；不在 H2 上执行整条 master（历史 changeset 含方言特化）
        String url = "jdbc:h2:mem:team-member-invitation-master-" + UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor()) {
            try (Liquibase liquibase = new Liquibase("db/changelog/master.xml", resources,
                    new JdbcConnection(connection))) {
                boolean included = liquibase.listUnrunChangeSets(new Contexts(), new LabelExpression()).stream()
                        .anyMatch(changeSet -> changeSet.getFilePath().endsWith("261218_add_team_member_invitation.xml"));
                assertTrue(included, "master.xml 应包含 261218_add_team_member_invitation.xml");
            }
        }
    }

    private static void insertInvitation(Connection connection, String uid, String orgUid, String tokenHash)
            throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bytedesk_team_member_invitation (uuid, org_uid, invite_type, token_hash, status, accepted_count, email_send_attempts, is_deleted, version) "
                        + "VALUES (?, ?, 'LINK', ?, 'OPEN', 0, 0, false, 0)")) {
            insert.setString(1, uid);
            insert.setString(2, orgUid);
            insert.setString(3, tokenHash);
            insert.executeUpdate();
        }
    }

    private static void insertAcceptance(Connection connection, String uid, String orgUid, String invitationUid,
            String userUid) throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bytedesk_team_member_invitation_acceptance (uuid, org_uid, invitation_uid, accepted_user_uid, accepted_at, is_deleted, version) "
                        + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, false, 0)")) {
            insert.setString(1, uid);
            insert.setString(2, orgUid);
            insert.setString(3, invitationUid);
            insert.setString(4, userUid);
            insert.executeUpdate();
        }
    }

    private static int count(Connection connection, String table) throws Exception {
        try (PreparedStatement count = connection.prepareStatement("SELECT COUNT(*) FROM " + table);
                var result = count.executeQuery()) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private static void migrate(String url, String changelogPath) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor();
                Liquibase liquibase = new Liquibase(changelogPath, resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
