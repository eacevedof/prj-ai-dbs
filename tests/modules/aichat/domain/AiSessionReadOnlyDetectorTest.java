package modules.aichat.domain;

import java.util.Map;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;

import modules.aichat.domain.services.AiSessionReadOnlyDetector;

/**
 * Donde el servidor puede mantener la sesion del chat en solo lectura: MySQL, PostgreSQL y SQLite, y no por tunel HTTP.
 */
final class AiSessionReadOnlyDetectorTest extends AbstractTestCase {

    private final AiSessionReadOnlyDetector detector = AiSessionReadOnlyDetector.getInstance();

    @Test
    void testMysqlPostgresqlAndSqliteKeepTheSessionReadOnly() {
        assertTrue(detector.isEnforced(getConnection(false), "mysql"));
        assertTrue(detector.isEnforced(getConnection(false), "pgsql"));
        assertTrue(detector.isEnforced(getConnection(false), "sqlite"));
    }

    @Test
    void testSqlServerAndFilesHaveNoSessionReadOnly() {
        assertFalse(detector.isEnforced(getConnection(false), "mssql"));
        assertFalse(detector.isEnforced(getConnection(false), "files"));
    }

    @Test
    void testTheHttpTunnelNeverKeepsTheSession() {
        assertFalse(detector.isEnforced(getConnection(true), "mysql"));
        assertFalse(detector.isEnforced(getConnection(true), "pgsql"));
    }

    private Map<String, Object> getConnection(boolean isHttpEnabled) {
        return Primitives.of(ConnectionsKeyEnum.HTTP_ENABLED, isHttpEnabled);
    }
}
