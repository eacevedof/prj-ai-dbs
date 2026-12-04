package modules.aichat.domain;

import java.util.Map;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;

import modules.aichat.domain.services.AiLocalConnectionDetector;

/**
 * Que conexiones son locales para el check "Escritura IA" (marcado por defecto solo en ellas).
 */
final class AiLocalConnectionDetectorTest extends AbstractTestCase {

    private final AiLocalConnectionDetector detector = AiLocalConnectionDetector.getInstance();

    @Test
    void testLoopbackAndLocalhostWithoutTunnelAreLocal() {
        assertTrue(detector.isLocal(getConnection("127.0.0.1", false, false), "mysql"));
        assertTrue(detector.isLocal(getConnection("127.0.1.1", false, false), "pgsql"));
        assertTrue(detector.isLocal(getConnection(" LOCALHOST ", false, false), "mssql"));
    }

    @Test
    void testSqliteAndFilesWithoutTunnelAreLocal() {
        assertTrue(detector.isLocal(getConnection("", false, false), "sqlite"));
        assertTrue(detector.isLocal(getConnection("", false, false), "files"));
    }

    @Test
    void testARemoteHostIsNotLocal() {
        assertFalse(detector.isLocal(getConnection("db.example.net", false, false), "mysql"));
        assertFalse(detector.isLocal(getConnection("10.0.0.5", false, false), "mysql"));
        assertFalse(detector.isLocal(getConnection("1270.0.0.1", false, false), "mysql"));
        assertFalse(detector.isLocal(getConnection("127.evil.com", false, false), "mysql"));
        assertFalse(detector.isLocal(getConnection("127.0.0.1.evil.com", false, false), "mysql"));
    }

    @Test
    void testATunnelIsNeverLocalBecause127IsTheRemoteServer() {
        assertFalse(detector.isLocal(getConnection("127.0.0.1", true, false), "mysql"));
        assertFalse(detector.isLocal(getConnection("127.0.0.1", false, true), "mysql"));
        assertFalse(detector.isLocal(getConnection("", false, true), "sqlite"));
    }

    private Map<String, Object> getConnection(String host, boolean isSshEnabled, boolean isHttpEnabled) {
        return Primitives.of(
            ConnectionsKeyEnum.HOST, host,
            ConnectionsKeyEnum.SSH_ENABLED, isSshEnabled,
            ConnectionsKeyEnum.HTTP_ENABLED, isHttpEnabled
        );
    }
}
