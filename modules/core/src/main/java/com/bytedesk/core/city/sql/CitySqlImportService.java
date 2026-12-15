/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-01-24
 * @Description: Async city SQL importer (non-blocking startup)
 */
package com.bytedesk.core.city.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.bytedesk.core.config.DatabaseTypeChecker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CitySqlImportService {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final ResourceLoader resourceLoader;
    private final DatabaseTypeChecker databaseTypeChecker;

    private static final int BATCH_SIZE = 1000;

    /**
     * Column order must match {@link CitySqlDumpParser#toJdbcArguments}.
     * The table is created by Hibernate (ddl-auto=update), so the dump's CREATE TABLE is not needed.
     */
    private static final String INSERT_SQL = "INSERT INTO bytedesk_core_city"
            + " (id, created_at, is_deleted, level_type, platform_type, uuid, updated_at, user_uid, version,"
            + " cap, code, is_hot, lat, lng, name, is_open, parent_id, pinyin, by_type)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    @Value("${bytedesk.city.import.enabled:false}")
    private boolean enabled;

    @Value("${bytedesk.city.import.force:false}")
    private boolean force;

    @Value("${bytedesk.city.import.delay-ms:10000}")
    private long delayMs;

    @Value("${bytedesk.city.import.lock-name:bytedesk:city:import}")
    private String lockName;

    @Value("${bytedesk.city.import.lock-timeout-seconds:0}")
    private int lockTimeoutSeconds;

    @Value("${bytedesk.city.import.staging-script:classpath:sql/city/bytedesk_core_city.sql}")
    private String stagingScript;

    @Value("${bytedesk.city.import.transform-script:}")
    private String transformScript;

    @Value("${bytedesk.city.import.fallback-staging-file:${user.dir}/city.sql}")
    private String fallbackStagingFile;

    @Value("${bytedesk.city.import.drop-staging-after:true}")
    private boolean dropStagingAfter;

    private final CityTelCodeInitializer cityTelCodeInitializer;

    /**
     * Holds the physical connection that owns the session-scoped database lock. Only touched by
     * the single import that currently owns the lock, so it needs no extra synchronization.
     */
    private volatile Connection lockConnection;

    @Async("applicationTaskExecutor")
    public void importInBackgroundIfNeeded() {
        doImport(true, this.force, this.delayMs);
    }

    /**
     * Manual trigger (e.g. admin click). Bypasses the 'enabled' gate and runs immediately.
     */
    @Async("applicationTaskExecutor")
    public void importNowAsync(boolean force) {
        doImport(false, force, 0L);
    }

    private void doImport(boolean requireEnabled, boolean forceImport, long delayMsToUse) {
        if (requireEnabled && !enabled) {
            return;
        }

        if (delayMsToUse > 0) {
            try {
                Thread.sleep(delayMsToUse);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }

        try {
            if (!forceImport && isTargetHasData()) {
                log.info("city import skipped: bytedesk_core_city already has data");
                return;
            }

            if (!acquireLock()) {
                log.info("city import skipped: lock not acquired: {}", lockName);
                return;
            }

            long startNs = System.nanoTime();
            try {
                Resource staging = resolveStagingResource();
                if (staging == null) {
                    log.warn(
                            "city import aborted: staging script not found. Set bytedesk.city.import.staging-script or provide fallback file {}",
                            fallbackStagingFile);
                    return;
                }

                Resource transform = null;
                if (transformScript != null && !transformScript.isBlank()) {
                    transform = resolveResource(transformScript);
                    if (transform == null) {
                        log.warn("city import: transform script not found, will continue with staging only: {}",
                                transformScript);
                    }
                }

                log.info("city import start: database={}, staging={}, transform={}, force={}",
                        databaseTypeChecker.getDatabaseType(),
                        staging.getDescription(),
                        transform == null ? "<embedded-in-staging-or-disabled>" : transform.getDescription(),
                        forceImport);

                long inserted = importRows(staging);
                if (transform != null) {
                    executeSqlScript(transform);
                }

                if (dropStagingAfter) {
                    try {
                        jdbcTemplate.execute("DROP TABLE IF EXISTS liangshibao_city");
                    } catch (Exception ex) {
                        log.warn("city import: failed to drop staging table liangshibao_city: {}", ex.getMessage());
                    }
                }

                long costMs = (System.nanoTime() - startNs) / 1_000_000L;
                log.info("city import finished in {} ms, inserted {} rows", costMs, inserted);

                // Populate tel_code from provinces.json after import
                try {
                    cityTelCodeInitializer.populateTelCodes();
                } catch (Exception ex) {
                    log.warn("city import: telCode population failed (non-fatal): {}", ex.getMessage());
                }
            } finally {
                releaseLock();
            }
        } catch (Exception e) {
            log.error("city import failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Import the MySQL dump's INSERT rows through JDBC so the same script works on every
     * supported database (MySQL/PostgreSQL/H2/KingBase) instead of executing the MySQL-only
     * DDL, LOCK TABLES and bit literals verbatim.
     */
    private long importRows(Resource staging) throws Exception {
        List<Object[]> batch = new ArrayList<>(BATCH_SIZE);
        long[] inserted = new long[1];
        CitySqlDumpParser.forEachRow(staging, row -> {
            batch.add(CitySqlDumpParser.toJdbcArguments(row));
            if (batch.size() >= BATCH_SIZE) {
                flush(batch, inserted);
            }
        });
        flush(batch, inserted);
        // Explicit ids were inserted; keep the identity/sequence in sync for rows created later.
        syncIdentitySequence();
        return inserted[0];
    }

    private void flush(List<Object[]> batch, long[] inserted) {
        if (batch.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(INSERT_SQL, batch);
        inserted[0] += batch.size();
        batch.clear();
    }

    private void syncIdentitySequence() {
        try {
            String databaseType = databaseTypeChecker.getDatabaseType();
            if ("PostgreSQL".equalsIgnoreCase(databaseType)) {
                jdbcTemplate.execute("SELECT setval(pg_get_serial_sequence('bytedesk_core_city', 'id'),"
                        + " COALESCE((SELECT MAX(id) FROM bytedesk_core_city), 1))");
            } else if ("MySQL".equalsIgnoreCase(databaseType)) {
                // MySQL disallows subqueries inside ALTER TABLE, so read MAX(id) first
                Long maxId = jdbcTemplate.queryForObject(
                        "SELECT COALESCE(MAX(id), 1) FROM bytedesk_core_city", Long.class);
                if (maxId != null) {
                    jdbcTemplate.execute("ALTER TABLE bytedesk_core_city AUTO_INCREMENT = " + (maxId + 1));
                }
            }
        } catch (Exception ex) {
            log.warn("city import: failed to sync identity sequence (non-fatal): {}", ex.getMessage());
        }
    }

    /**
     * Database-level named lock so concurrent imports (multi-instance, repeated admin clicks)
     * do not insert duplicates. MySQL uses GET_LOCK, PostgreSQL/KingBase a session advisory lock.
     * <p>
     * Both are session/connection scoped, so acquire and release must run on the same physical
     * connection; a pooled {@link JdbcTemplate} call would otherwise lock on one connection and
     * try to unlock on another, leaving the lock held until the pool recycles it.
     */
    private boolean acquireLock() {
        String databaseType = databaseTypeChecker.getDatabaseType();
        try {
            if ("MySQL".equalsIgnoreCase(databaseType)) {
                return acquireLockOnDedicatedConnection("SELECT GET_LOCK(?, ?)", true);
            }
            if ("PostgreSQL".equalsIgnoreCase(databaseType)) {
                return acquireLockOnDedicatedConnection("SELECT pg_try_advisory_lock(hashtext(?))", false);
            }
        } catch (Exception ex) {
            log.warn("city import: failed to acquire database lock, continuing without it: {}", ex.getMessage());
            closeLockConnection();
        }
        return true;
    }

    /**
     * Opens a dedicated connection (so the session lock survives across statements) and takes
     * the named lock on it. The connection is only kept when the lock was actually acquired;
     * otherwise it is closed here to avoid leaking a pooled connection.
     */
    private boolean acquireLockOnDedicatedConnection(String sql, boolean withTimeout) throws SQLException {
        Connection connection = dataSource.getConnection();
        boolean locked = false;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, lockName);
            if (withTimeout) {
                ps.setInt(2, lockTimeoutSeconds);
            }
            try (ResultSet rs = ps.executeQuery()) {
                locked = rs.next() && rs.getBoolean(1);
            }
        } finally {
            if (locked) {
                lockConnection = connection;
            } else {
                try {
                    connection.close();
                } catch (Exception ex) {
                    log.debug("city import: close unused lock connection failed: {}", ex.getMessage());
                }
            }
        }
        return locked;
    }

    private void releaseLock() {
        if (lockConnection == null) {
            return;
        }
        try {
            String databaseType = databaseTypeChecker.getDatabaseType();
            String sql = "MySQL".equalsIgnoreCase(databaseType)
                    ? "SELECT RELEASE_LOCK(?)"
                    : "SELECT pg_advisory_unlock(hashtext(?))";
            try (PreparedStatement ps = lockConnection.prepareStatement(sql)) {
                ps.setString(1, lockName);
                ps.execute();
            }
        } catch (Exception ex) {
            log.debug("city import: release lock failed: {}", ex.getMessage());
        } finally {
            closeLockConnection();
        }
    }

    private void closeLockConnection() {
        if (lockConnection == null) {
            return;
        }
        try {
            lockConnection.close();
        } catch (Exception ex) {
            log.debug("city import: close lock connection failed: {}", ex.getMessage());
        }
        lockConnection = null;
    }

    private boolean isTargetHasData() {
        try {
            Long cnt = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM bytedesk_core_city", Long.class);
            return cnt != null && cnt > 0;
        } catch (Exception e) {
            // 表还未创建/无权限等情况：不在这里强行失败，交给后续日志提示
            log.warn("city import: cannot check bytedesk_core_city row count: {}", e.getMessage());
            return false;
        }
    }

    private Resource resolveStagingResource() {
        Resource resource = resolveResource(stagingScript);
        if (resource != null) {
            return resource;
        }
        String fallbackLocation = fallbackStagingFile;
        if (fallbackLocation != null && !fallbackLocation.isBlank()
                && !(fallbackLocation.startsWith("classpath:") || fallbackLocation.startsWith("file:"))) {
            fallbackLocation = "file:" + fallbackLocation;
        }
        Resource fallback = resolveResource(fallbackLocation);
        if (fallback != null) {
            return fallback;
        }
        return null;
    }

    private Resource resolveResource(String location) {
        if (location == null || location.isBlank()) {
            return null;
        }
        try {
            Resource resource = resourceLoader.getResource(location);
            if (resource.exists()) {
                return resource;
            }
        } catch (Exception e) {
            // ignore
        }
        return null;
    }

    private void executeSqlScript(Resource script) {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.setContinueOnError(false);
        populator.setIgnoreFailedDrops(true);
        populator.addScript(script);
        populator.execute(dataSource);
    }
}
