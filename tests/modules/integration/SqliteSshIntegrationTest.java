package modules.integration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.testconnection.TestConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.application.testconnection.TestConnectionService;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;
import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.domain.exceptions.SqliteFileNotFoundException;

import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsResultDto;
import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.listtablecolumns.ListTableColumnsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsService;
import modules.explorer.application.listdatabases.ListDatabasesService;
import modules.explorer.application.listtablecolumns.ListTableColumnsService;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryResultDto;
import modules.query.application.executequery.ExecuteQueryService;

/**
 * task-005: un SQLite del servidor leido por SSH con sqlite3. Solo con AIDBS_TEST_SSH=sshHost:sshPuerto:usuario:password:...
 * y AIDBS_TEST_SQLITE_FROM_SSH=ruta del fichero en el sshd (make test-mysql levanta el sshd y siembra
 * /data/it db/o'brien.sqlite desde tests/docker/sqlite-ssh-seed.sql).
 */
final class SqliteSshIntegrationTest extends AbstractTestCase {

    private static final String MAIN = "main";
    private static final String EXPLORER_SESSION = "ctab-litessh:explorer";
    private static final String QUERY_SESSION = "ctab-litessh:query-1";
    private static final String PWNED_FILE = "/tmp/pwned";

    private static String[] ssh;
    private static String remotePath;
    private static String connectionUuid;

    @BeforeAll
    static void createConnection() throws IOException {
        String testSsh = System.getenv("AIDBS_TEST_SSH");
        String testSqlite = System.getenv("AIDBS_TEST_SQLITE_FROM_SSH");
        Assumptions.assumeTrue(testSsh != null && !testSsh.isBlank(), "AIDBS_TEST_SSH not set: SQLite over SSH test skipped");
        Assumptions.assumeTrue(testSqlite != null && !testSqlite.isBlank(), "AIDBS_TEST_SQLITE_FROM_SSH not set: SQLite over SSH test skipped");
        bootFreshDatabase("SqliteSshIntegrationTest");
        ssh = testSsh.split(":", 6);
        remotePath = testSqlite;
        connectionUuid = String.valueOf(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(getForm(remotePath)))
            .getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    @AfterAll
    static void closeSessions() {
        TargetSessionFactory.getInstance().closeAll();
    }

    @Test
    void testConnectionTestGivesTheVersionAndAMissingFileFails() throws SQLException {
        String version = TestConnectionService.getInstance().invoke(TestConnectionDto.fromPrimitives(getForm(remotePath))).getServerVersion();
        String missingPath = remotePath + ".nope";
        SQLException missingFile = assertThrows(SQLException.class, () -> TestConnectionService.getInstance().invoke(
            TestConnectionDto.fromPrimitives(getForm(missingPath))
        ));

        assertTrue(version.startsWith("3."));
        assertFalse(SqliteFileNotFoundException.class.isAssignableFrom(missingFile.getClass()));
        assertTrue(missingFile.getMessage().contains(missingPath));
    }

    @Test
    void testExplorerReadsTheRemoteSchema() throws SQLException {
        List<String> databases = ListDatabasesService.getInstance().invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION
        ))).getDatabaseNames();
        ListDatabaseObjectsResultDto objects = ListDatabaseObjectsService.getInstance().invoke(ListDatabaseObjectsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN
        )));
        List<Map<String, Object>> columns = ListTableColumnsService.getInstance().invoke(ListTableColumnsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        ))).getColumns();

        assertEquals(List.of(MAIN), databases);
        assertEquals(List.of("customers", "orders"), objects.getTables());
        assertEquals(List.of("v_customers"), objects.getViews());
        assertEquals(5, columns.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSelectKeepsQuotesNewlinesBlobsAndNulls() {
        List<List<Object>> rows = (List<List<Object>>) execute("SELECT id, name, notes, avatar, score FROM customers ORDER BY id")
            .getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertEquals(2, rows.size());
        assertEquals(Arrays.asList("1", "O'Brien", "line1\nline2", "0x00FF10", "1.5"), toStrings(rows.get(0)));
        assertEquals(Arrays.asList("2", "Ana", null, null, null), toStrings(rows.get(1)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSelectWithoutRowsHasNoColumnsNorRows() {
        Map<String, Object> result = execute("SELECT * FROM customers WHERE id < 0").getResults().getFirst();

        assertEquals(0, ((List<Object>) result.get(QueryKeyEnum.ROWS)).size());
        assertEquals(0, ((List<Object>) result.get(QueryKeyEnum.COLUMN_NAMES)).size());
    }

    @Test
    void testWritesAndAttachFailAndTheFileDoesNotChange() throws SQLException, JSchException, IOException {
        String hashBefore = runRemote("sha256sum " + getShellQuoted(remotePath));
        Connection connection = TargetSessionFactory.getInstance().getSession(connectionUuid, QUERY_SESSION + "-write");

        try (Statement statement = connection.createStatement()) {
            SQLException insert = assertThrows(SQLException.class, () -> statement.execute("INSERT INTO orders VALUES (9, 1, 1)"));
            SQLException drop = assertThrows(SQLException.class, () -> statement.execute("DROP TABLE orders"));
            assertThrows(SQLException.class, () -> statement.execute("ATTACH '/tmp/x.db' AS x"));

            assertTrue(insert.getMessage().contains("read-only"));
            assertTrue(drop.getMessage().contains("read-only"));
        }
        assertEquals(hashBefore, runRemote("sha256sum " + getShellQuoted(remotePath)));
        assertTrue(hashBefore.contains(" "));
    }

    @Test
    void testDotLineAfterAComment() throws SQLException, JSchException, IOException {
        Connection connection = TargetSessionFactory.getInstance().getSession(connectionUuid, QUERY_SESSION + "-dot");

        try (Statement statement = connection.createStatement()) {
            SQLException dotLine = assertThrows(SQLException.class, () -> statement.execute("-- x\n.shell touch " + PWNED_FILE));

            assertTrue(dotLine.getMessage().contains("dot"));
        }
        assertEquals("absent", runRemote("test -e " + PWNED_FILE + " && echo present || echo absent").trim());
    }

    private static Map<String, Object> getForm(String path) {
        return Primitives.of(
            "connectionName", "it-lite-ssh", "dbEngine", "sqlite", "databaseName", path,
            "sshEnabled", true, "sshHost", ssh[0], "sshPort", ssh[1], "sshUser", ssh[2], "sshPassword", ssh[3]
        );
    }

    private static ExecuteQueryResultDto execute(String sql) {
        return ExecuteQueryService.getInstance().invoke(ExecuteQueryDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", QUERY_SESSION,
            "databaseName", MAIN,
            "sqlQuery", sql,
            "maxRows", 0,
            "isConfirmed", false
        )));
    }

    private static List<String> toStrings(List<Object> cells) {
        return cells.stream().map(cell -> cell == null ? null : String.valueOf(cell)).toList();
    }

    private static String getShellQuoted(String text) {
        return "'" + text.replace("'", "'\\''") + "'";
    }

    /**
     * Lanza un comando de verificacion en el sshd por un ChannelExec propio (nunca el de la app) y devuelve su salida.
     */
    private static String runRemote(String command) throws JSchException, IOException {
        ConnectionEntity connectionEntity = ConnectionsReaderSqliteRepository.getInstance().getConnectionByUuid(connectionUuid);
        Session session = SshTunnelComponent.getInstance().openSession(ConnectionAdapterFactory.getInstance().getSshTarget(connectionEntity));
        try {
            ChannelExec channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(command);
            InputStream stdout = channel.getInputStream();
            channel.connect(10000);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            stdout.transferTo(output);
            channel.disconnect();
            return output.toString(StandardCharsets.UTF_8);
        }
        finally {
            session.disconnect();
        }
    }
}
