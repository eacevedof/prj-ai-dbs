package modules.integration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.enums.ExceptionEnum;
import modules.shared.domain.Primitives;
import modules.shared.domain.exceptions.FieldsException;
import modules.shared.domain.exceptions.InfraException;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createsqlitefile.CreateSqliteFileDto;
import modules.connections.application.testconnection.TestConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.application.createsqlitefile.CreateSqliteFileService;
import modules.connections.application.testconnection.TestConnectionService;
import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.domain.exceptions.ConnectionsException;
import modules.connections.domain.exceptions.SqliteFileNotFoundException;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.mothers.TableDefinitionMother;
import modules.explorer.application.createtable.CreateTableDto;
import modules.explorer.application.droptable.DropTableDto;
import modules.explorer.application.droptables.DropTablesDto;
import modules.explorer.application.droptables.DropTablesResultDto;
import modules.explorer.application.duplicatetable.DuplicateTableDto;
import modules.explorer.application.emptydatabase.EmptyDatabaseDto;
import modules.explorer.application.emptydatabase.EmptyDatabaseResultDto;
import modules.explorer.application.gettableinfo.GetTableInfoDto;
import modules.explorer.application.gettableinfo.GetTableInfoResultDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsResultDto;
import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.listtablecolumns.ListTableColumnsDto;
import modules.explorer.application.truncatetable.TruncateTableDto;
import modules.explorer.application.createtable.CreateTableService;
import modules.explorer.application.droptable.DropTableService;
import modules.explorer.application.droptables.DropTablesService;
import modules.explorer.application.duplicatetable.DuplicateTableService;
import modules.explorer.application.emptydatabase.EmptyDatabaseService;
import modules.explorer.application.gettableinfo.GetTableInfoService;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsService;
import modules.explorer.application.listdatabases.ListDatabasesService;
import modules.explorer.application.listtablecolumns.ListTableColumnsService;
import modules.explorer.application.truncatetable.TruncateTableService;
import modules.explorer.domain.exceptions.ExplorerException;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.domain.enums.TableChangeKeyEnum;
import modules.query.domain.services.TableDataQueryBuilder;
import modules.query.application.applytablechanges.ApplyTableChangesDto;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryResultDto;
import modules.query.application.applytablechanges.ApplyTableChangesService;
import modules.query.application.executequery.ExecuteQueryService;

import modules.dbcopy.domain.enums.DbCopyKeyEnum;
import modules.dbcopy.domain.enums.DbCopyObjectTypeEnum;
import modules.dbcopy.application.copydatabase.CopyDatabaseDto;
import modules.dbcopy.application.copydatabase.CopyDatabaseResultDto;
import modules.dbcopy.application.copydatabase.CopyDatabaseService;

/**
 * SQLite: sin servidor, asi que corre siempre, sobre un fichero en target/. Con AIDBS_TEST_HTTP y
 * AIDBS_TEST_SQLITE_TUNNEL=clave|carpetaDelHost|password (la carpeta que el tunel PHP ve con esa clave en su lista
 * de BDs), tambien por el tunel HTTP (.../sqlite).
 */
final class SqliteIntegrationTest extends AbstractTestCase {

    private static final String MAIN = "main";
    private static final String EXPLORER_SESSION = "ctab-lite:explorer";
    private static final String QUERY_SESSION = "ctab-lite:query-1";

    private static Path sqliteFile;
    private static String connectionUuid;

    @BeforeAll
    static void seedFile() throws Exception {
        bootFreshDatabase("SqliteIntegrationTest");
        sqliteFile = Path.of("target", "aidbs-it-target.sqlite").toAbsolutePath();
        Files.deleteIfExists(sqliteFile);
        Files.createFile(sqliteFile);
        connectionUuid = createConnection(Primitives.of("connectionName", "lite-it", "dbEngine", "sqlite", "databaseName", sqliteFile.toString()));
        seed(connectionUuid, QUERY_SESSION);
    }

    @AfterAll
    static void closeSessions() throws SQLException {
        TargetSessionFactory.getInstance().closeAll();
    }

    @Test
    void testConnectionTestNeedsAnExistingFileAndNoServerFields() throws SQLException {
        String version = TestConnectionService.getInstance().invoke(TestConnectionDto.fromPrimitives(Primitives.of(
            "connectionName", "lite-test", "dbEngine", "sqlite", "databaseName", sqliteFile.toString()
        ))).getServerVersion();
        SqliteFileNotFoundException missingFile = assertThrows(SqliteFileNotFoundException.class, () -> TestConnectionService.getInstance().invoke(
            TestConnectionDto.fromPrimitives(Primitives.of("connectionName", "lite-missing", "dbEngine", "sqlite", "databaseName", sqliteFile + ".nope"))
        ));
        FieldsException withSsh = assertThrows(FieldsException.class, () -> CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(Primitives.of(
            "connectionName", "lite-ssh", "dbEngine", "sqlite", "databaseName", "",
            "sshEnabled", true, "sshHost", "h", "sshUser", "u", "sshPassword", "p"
        ))));

        assertTrue(version.startsWith("SQLite 3."));
        assertTrue(missingFile.getMessage().contains("SQLite file not found"));
        assertTrue(missingFile.getMessage().startsWith("Connection lite-missing failed: "));
        assertFalse(Files.exists(Path.of(sqliteFile + ".nope")));
        assertEquals(sqliteFile + ".nope", missingFile.getSqlitePath());
        assertEquals(2, withSsh.getErrors().size());
    }

    /**
     * Punto 6: una ruta que no es carpeta ni fichero ya no se guarda tal cual (la conexion fallaba al abrirla): sale la
     * ruta para ofrecer crearlo; creado vacio, se guarda y conecta.
     */
    @Test
    void testSavingAMissingSqliteFileAsksToCreateItFirst() throws IOException, SQLException {
        Path missingFile = Path.of("target", "aidbs-it-missing", "demo-sqlite").toAbsolutePath();
        Files.deleteIfExists(missingFile);
        Map<String, Object> form = Primitives.of("connectionName", "lite-missing-save", "dbEngine", "sqlite", "databaseName", missingFile.toString());

        SqliteFileNotFoundException notFound = assertThrows(SqliteFileNotFoundException.class, () -> createConnection(form));
        String createdPath = CreateSqliteFileService.getInstance().invoke(CreateSqliteFileDto.fromPrimitives(Primitives.of(
            "sqlitePath", notFound.getSqlitePath()
        ))).getSqlitePath();
        String savedUuid = createConnection(form);
        List<String> databases = ListDatabasesService.getInstance().invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", savedUuid, "sessionKey", "ctab-lite-missing:explorer"
        ))).getDatabaseNames();

        assertEquals(missingFile.toString(), createdPath);
        assertEquals(0L, Files.size(missingFile));
        assertEquals(List.of(MAIN), databases);
        assertThrows(ConnectionsException.class, () -> CreateSqliteFileService.getInstance().invoke(CreateSqliteFileDto.fromPrimitives(Primitives.of(
            "sqlitePath", missingFile.getParent().toString()
        ))));
        TargetSessionFactory.getInstance().closeSessions("ctab-lite-missing");
    }

    /**
     * Punto 11: copiar a un SQLite local con una BD que no existe crea &lt;bd&gt;.sqlite junto al fichero de la
     * conexion destino y la copia va ahi (con su indice UNIQUE, que en una BD adjunta lleva la BD delante del indice).
     */
    @Test
    void testCopyToANewSqliteDatabaseCreatesItsFileNextToTheConnection() throws IOException, SQLException {
        Path targetFile = Path.of("target", "aidbs-it-copy-target.sqlite").toAbsolutePath();
        Path newDatabaseFile = targetFile.resolveSibling("jy_lite_copy.sqlite");
        Files.deleteIfExists(targetFile);
        Files.deleteIfExists(newDatabaseFile);
        Files.createFile(targetFile);
        String targetUuid = createConnection(Primitives.of("connectionName", "lite-copy-target", "dbEngine", "sqlite", "databaseName", targetFile.toString()));

        CopyDatabaseResultDto result = CopyDatabaseService.getInstance().invoke(CopyDatabaseDto.fromPrimitives(Primitives.of(
            "sourceConnectionUuid", connectionUuid,
            "sourceDatabase", MAIN,
            "targetConnectionUuid", targetUuid,
            "targetDatabase", "jy_lite_copy",
            "objects", Primitives.of(DbCopyObjectTypeEnum.TABLE, List.of("customers")),
            "isDropIfExists", true,
            "isBulkInsert", true
        )));
        String copyUuid = createConnection(Primitives.of("connectionName", "lite-copy-new", "dbEngine", "sqlite", "databaseName", newDatabaseFile.toString()));
        String copyCounts = getFirstCell(copyUuid, "ctab-lite-copy:query-1",
            "SELECT (SELECT COUNT(*) FROM customers) || '|' || (SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND sql IS NOT NULL)");
        String sourceCount = getFirstCell(connectionUuid, QUERY_SESSION, "SELECT COUNT(*) FROM customers");

        assertEquals(String.valueOf(result.getObjects()) + " errors: 0", String.valueOf(result.getObjects()) + " errors: " + result.getErrorCount());
        assertTrue(Files.size(newDatabaseFile) > 0);
        assertEquals(sourceCount + "|1", copyCounts);
        assertEquals(0L, Files.size(targetFile));
        TargetSessionFactory.getInstance().closeSessions("ctab-lite-copy");
    }

    /**
     * Una tabla cuyo INSERT viola la clave primaria del destino (la copia se repite sin borrar) falla dentro de la
     * transaccion del destino, que escala InfraException: la copia no se corta, la tabla queda como fallo en el resumen
     * con el mensaje del driver y la siguiente se copia (excepcion documentada en ai-dbs-code 2.0.1.13).
     */
    @Test
    void testCopyKeepsGoingWhenATableFailsInTheTargetTransaction() throws IOException, SQLException {
        execute(connectionUuid, QUERY_SESSION, MAIN, """
            CREATE TABLE copy_fail (id INTEGER PRIMARY KEY, txt TEXT);
            INSERT INTO copy_fail (txt) VALUES ('uno'), ('dos');
            CREATE TABLE copy_ok (id INTEGER PRIMARY KEY, txt TEXT);
            INSERT INTO copy_ok (txt) VALUES ('tres');
            """, 0);
        Path targetFile = Path.of("target", "aidbs-it-copy-fail-target.sqlite").toAbsolutePath();
        Files.deleteIfExists(targetFile);
        Files.deleteIfExists(targetFile.resolveSibling("jy_lite_fail.sqlite"));
        Files.createFile(targetFile);
        String targetUuid = createConnection(Primitives.of("connectionName", "lite-fail-target", "dbEngine", "sqlite", "databaseName", targetFile.toString()));
        CopyDatabaseResultDto result;
        try {
            copyTables(targetUuid, List.of("copy_fail"));
            result = copyTables(targetUuid, List.of("copy_fail", "copy_ok"));
        }
        finally {
            // las tablas de origen se quitan: otros tests cuentan las tablas de main
            execute(connectionUuid, QUERY_SESSION, MAIN, "DROP TABLE copy_fail; DROP TABLE copy_ok;", 0);
        }
        Map<String, Object> failedObject = result.getObjects().stream()
            .filter(object -> "copy_fail".equals(object.get(DbCopyKeyEnum.OBJECT_NAME))).findFirst().orElseThrow();
        Map<String, Object> okObject = result.getObjects().stream()
            .filter(object -> "copy_ok".equals(object.get(DbCopyKeyEnum.OBJECT_NAME))).findFirst().orElseThrow();

        assertEquals(1, result.getErrorCount());
        assertEquals(1, result.getOkCount());
        assertFalse(Primitives.getBool(failedObject.get(DbCopyKeyEnum.IS_OK)));
        assertFalse(String.valueOf(failedObject.get(DbCopyKeyEnum.MESSAGE)).isBlank());
        assertTrue(Primitives.getBool(okObject.get(DbCopyKeyEnum.IS_OK)));
        TargetSessionFactory.getInstance().closeSessions("ctab-lite-fail");
    }

    private CopyDatabaseResultDto copyTables(String targetUuid, List<String> tableNames) throws SQLException {
        return CopyDatabaseService.getInstance().invoke(CopyDatabaseDto.fromPrimitives(Primitives.of(
            "sourceConnectionUuid", connectionUuid,
            "sourceDatabase", MAIN,
            "targetConnectionUuid", targetUuid,
            "targetDatabase", "jy_lite_fail",
            "objects", Primitives.of(DbCopyObjectTypeEnum.TABLE, tableNames),
            "isDropIfExists", false,
            "isBulkInsert", false
        )));
    }

    @Test
    void testExplorerReadsSqliteMasterAndPragmas() throws SQLException {
        List<String> databases = ListDatabasesService.getInstance().invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION
        ))).getDatabaseNames();
        ListDatabaseObjectsResultDto objects = ListDatabaseObjectsService.getInstance().invoke(ListDatabaseObjectsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN
        )));
        List<Map<String, Object>> columns = ListTableColumnsService.getInstance().invoke(ListTableColumnsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        ))).getColumns();
        GetTableInfoResultDto tableInfo = GetTableInfoService.getInstance().invoke(GetTableInfoDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        )));

        assertEquals(List.of(MAIN), databases);
        assertEquals(List.of("customers", "notes"), objects.getTables());
        assertEquals(List.of("v_active"), objects.getViews());
        assertEquals(List.of(), objects.getFunctions());
        assertEquals(List.of("tr_email"), objects.getTriggers());
        assertEquals(5, columns.size());
        assertEquals("PRI", columns.getFirst().get(ExplorerKeyEnum.COLUMN_KEY));
        assertEquals("auto_increment", columns.getFirst().get(ExplorerKeyEnum.EXTRA));
        assertEquals("UNI", columns.get(1).get(ExplorerKeyEnum.COLUMN_KEY));
        assertEquals("varchar", columns.get(1).get(ExplorerKeyEnum.DATA_TYPE));
        assertTrue(tableInfo.getCreateStatement().startsWith("CREATE TABLE customers ("));
        assertTrue(tableInfo.getCreateStatement().contains("CREATE TRIGGER tr_email"));
        assertEquals(3L, ((Number) tableInfo.getStatus().get("table_rows")).longValue());
        assertEquals("PRIMARY", tableInfo.getIndexes().getFirst().get("index_name"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSelectBlobNullAndActiveDatabase() throws SQLException {
        ExecuteQueryResultDto result = execute(connectionUuid, QUERY_SESSION, MAIN, "SELECT name, avatar, active FROM customers ORDER BY id", 0);
        List<List<String>> rows = (List<List<String>>) result.getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertEquals(MAIN, result.getCurrentDatabase());
        assertEquals("Ána", rows.getFirst().get(0));
        assertEquals("0xCAFEBABE", rows.getFirst().get(1));
        assertEquals(null, rows.get(1).get(0));
        assertEquals("Carla; con 'comillas'", rows.get(2).get(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGridChangesAreAtomic() throws SQLException {
        int affectedRows = applyChanges(connectionUuid, "ctab-lite:data-1", List.of(
            change(TableChangeKeyEnum.TYPE_DELETE, Map.of("id", "3"), Map.of()),
            change(TableChangeKeyEnum.TYPE_UPDATE, Map.of("id", "1"), Map.of("txt", "it's new")),
            change(TableChangeKeyEnum.TYPE_INSERT, Map.of(), Map.of())
        ));
        InfraException rowGone = assertThrows(InfraException.class, () -> applyChanges(connectionUuid, "ctab-lite:data-1", List.of(
            change(TableChangeKeyEnum.TYPE_UPDATE, Map.of("id", "2"), Map.of("txt", "changed")),
            change(TableChangeKeyEnum.TYPE_DELETE, Map.of("id", "99"), Map.of())
        )));
        List<List<String>> rows = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, "SELECT id, txt FROM notes ORDER BY id", 0)
            .getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertEquals(3, affectedRows);
        assertTrue(rowGone.getMessage().contains("Expected 1 row"));
        assertTrue(rowGone.getCause() instanceof SQLException);
        assertEquals(List.of("1", "it's new"), rows.getFirst());
        assertEquals(List.of("2", "dos"), rows.get(1));
        assertEquals(3, rows.size());
    }

    /**
     * Feature 13 con SQLite: el tunel PHP en .../sqlite abre un fichero de su lista por la clave.
     */
    @Test
    @SuppressWarnings("unchecked")
    void testHttpTunnelToSqlite() throws Exception {
        String testHttp = System.getenv("AIDBS_TEST_HTTP");
        String sqliteTunnel = System.getenv("AIDBS_TEST_SQLITE_TUNNEL");
        Assumptions.assumeTrue(testHttp != null && sqliteTunnel != null, "HTTP tunnel to SQLite not configured");
        String[] keyDirPassword = sqliteTunnel.split("\\|", 3);
        Path tunnelFile = Path.of(keyDirPassword[1], Path.of(keyDirPassword[0]).getFileName().toString());
        Files.deleteIfExists(tunnelFile);
        Files.createFile(tunnelFile);
        String localUuid = createConnection(Primitives.of("connectionName", "lite-it-seed", "dbEngine", "sqlite", "databaseName", tunnelFile.toString()));
        seed(localUuid, "ctab-lite-seed:query-1");
        TargetSessionFactory.getInstance().closeSessions("ctab-lite-seed");

        Map<String, Object> tunnelForm = Primitives.of(
            "connectionName", "lite-it-tunnel", "dbEngine", "sqlite", "databaseName", keyDirPassword[0], "userPassword", keyDirPassword[2],
            "httpEnabled", true, "httpUrl", testHttp.split("\\|")[0], "httpTimeoutS", 20
        );
        String version = TestConnectionService.getInstance().invoke(TestConnectionDto.fromPrimitives(tunnelForm)).getServerVersion();
        String tunnelUuid = createConnection(tunnelForm);
        ListDatabaseObjectsResultDto objects = ListDatabaseObjectsService.getInstance().invoke(ListDatabaseObjectsDto.fromPrimitives(Primitives.of(
            "connectionUuid", tunnelUuid, "sessionKey", "ctab-litet:explorer", "databaseName", MAIN
        )));
        List<Map<String, Object>> columns = ListTableColumnsService.getInstance().invoke(ListTableColumnsDto.fromPrimitives(Primitives.of(
            "connectionUuid", tunnelUuid, "sessionKey", "ctab-litet:explorer", "databaseName", MAIN, "tableName", "customers"
        ))).getColumns();
        List<List<String>> rows = (List<List<String>>) execute(tunnelUuid, "ctab-litet:query-1", MAIN,
            "SELECT name FROM customers ORDER BY id", 0).getResults().getFirst().get(QueryKeyEnum.ROWS);
        int affectedRows = applyChanges(tunnelUuid, "ctab-litet:data-1", List.of(
            change(TableChangeKeyEnum.TYPE_UPDATE, Map.of("id", "1"), Map.of("txt", "it's \\ ok")),
            change(TableChangeKeyEnum.TYPE_DELETE, Map.of("id", "3"), Map.of())
        ));
        SQLException rowGone = assertThrows(SQLException.class, () -> applyChanges(tunnelUuid, "ctab-litet:data-1", List.of(
            change(TableChangeKeyEnum.TYPE_UPDATE, Map.of("id", "2"), Map.of("txt", "lost")),
            change(TableChangeKeyEnum.TYPE_DELETE, Map.of("id", "99"), Map.of())
        )));
        List<List<String>> notes = (List<List<String>>) execute(tunnelUuid, "ctab-litet:query-1", MAIN, "SELECT id, txt FROM notes ORDER BY id", 0)
            .getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertTrue(version.contains("SQLite"));
        assertEquals(List.of("customers", "notes"), objects.getTables());
        assertEquals("PRI", columns.getFirst().get(ExplorerKeyEnum.COLUMN_KEY));
        assertEquals("Ána", rows.getFirst().getFirst());
        assertEquals(2, affectedRows);
        assertTrue(rowGone.getMessage().contains("Expected 1 row"));
        assertEquals(List.of(List.of("1", "it's \\ ok"), List.of("2", "dos")), notes);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDuplicateTableCopiesStructureAndData() throws SQLException {
        String copyTableName = DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        ))).getCopyTableName();
        List<List<String>> counts = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN,
            "SELECT (SELECT COUNT(*) FROM %s), (SELECT COUNT(*) FROM customers)".formatted(copyTableName), 0).getResults().getFirst().get(QueryKeyEnum.ROWS);
        execute(connectionUuid, QUERY_SESSION, MAIN, "DROP TABLE %s".formatted(copyTableName), 0);

        assertTrue(copyTableName.matches("customers_copy_[0-9]{14}"));
        assertEquals(counts.getFirst().get(0), counts.getFirst().get(1));
        assertNotEquals("0", counts.getFirst().get(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testFilterByAHostileCellValueOnlyFilters() {
        String hostileValue = "x\\'); DROP TABLE notes; --";
        String countSql = "SELECT COUNT(*) FROM notes";
        List<List<String>> countBefore = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS);
        execute(connectionUuid, QUERY_SESSION, MAIN, "INSERT INTO notes (txt) VALUES ('x' || char(92) || '''); DROP TABLE notes; --')", 0);
        String condition = TableDataQueryBuilder.getInstance("sqlite").getColumnCondition("txt", "=", hostileValue);

        ExecuteQueryResultDto filtered = execute(connectionUuid, QUERY_SESSION, MAIN, "SELECT txt FROM notes WHERE " + condition, 0);
        execute(connectionUuid, QUERY_SESSION, MAIN, "DELETE FROM notes WHERE " + condition, 0);
        List<List<String>> countAfter = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertEquals(1, filtered.getResults().size());
        assertEquals(List.of(List.of(hostileValue)), filtered.getResults().getFirst().get(QueryKeyEnum.ROWS));
        assertEquals(countBefore, countAfter);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDuplicateTableOntoAnExistingTableKeepsThatTable() {
        assertThrows(SQLException.class, () -> DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers",
            "copyTableName", "notes"
        ))));
        List<List<String>> notesCount = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN,
            "SELECT COUNT(*) FROM notes", 0).getResults().getFirst().get(QueryKeyEnum.ROWS);

        assertEquals("3", notesCount.getFirst().getFirst());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDropTableAsksForConfirmationOnProductionAndDropsTheTable() throws SQLException, IOException {
        String copyTableName = DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        ))).getCopyTableName();
        String productionUuid = createConnection(Primitives.of(
            "connectionName", "lite-prod", "dbEngine", "sqlite", "databaseName", sqliteFile.toString(), "isProduction", true
        ));
        String countSql = "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '%s'".formatted(copyTableName);

        ExplorerException notConfirmed = assertThrows(ExplorerException.class, () -> dropTable(productionUuid, copyTableName, false));
        String countAfterRefusal = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();
        String dropSql = dropTable(connectionUuid, copyTableName, false);
        String countAfterDrop = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();

        assertEquals(ExceptionEnum.CODE_PRECONDITION_REQUIRED, notConfirmed.getCode());
        assertEquals("1", countAfterRefusal);
        assertEquals("DROP TABLE \"%s\"".formatted(copyTableName), dropSql);
        assertEquals("0", countAfterDrop);
        assertThrows(SQLException.class, () -> dropTable(productionUuid, copyTableName, true));
        ExplorerException withoutDatabase = assertThrows(ExplorerException.class, () -> DropTableService.getInstance().invoke(DropTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", "", "tableName", "notes", "isConfirmed", true
        ))));
        assertEquals(ExceptionEnum.CODE_BAD_REQUEST, withoutDatabase.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTruncateTableAsksForConfirmationOnProductionAndEmptiesTheTable() throws SQLException, IOException {
        String copyTableName = DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers"
        ))).getCopyTableName();
        String productionUuid = createConnection(Primitives.of(
            "connectionName", "lite-prod-truncate", "dbEngine", "sqlite", "databaseName", sqliteFile.toString(), "isProduction", true
        ));
        String countSql = "SELECT COUNT(*) FROM \"%s\"".formatted(copyTableName);

        ExplorerException notConfirmed = assertThrows(ExplorerException.class, () -> truncateTable(productionUuid, copyTableName, false));
        String countAfterRefusal = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();
        String truncateSql = truncateTable(productionUuid, copyTableName, true);
        String countAfterTruncate = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();

        assertEquals(ExceptionEnum.CODE_PRECONDITION_REQUIRED, notConfirmed.getCode());
        assertNotEquals("0", countAfterRefusal);
        assertEquals("DELETE FROM \"%s\"".formatted(copyTableName), truncateSql);
        assertEquals("0", countAfterTruncate);
        dropTable(connectionUuid, copyTableName, false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDropTablesAsksForConfirmationOnProductionAndDropsThemAll() throws SQLException, IOException {
        List<String> copyTableNames = List.of(
            DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers", "copyTableName", "customers_group_a"
            ))).getCopyTableName(),
            DuplicateTableService.getInstance().invoke(DuplicateTableDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN, "tableName", "customers", "copyTableName", "customers_group_b"
            ))).getCopyTableName()
        );
        String productionUuid = createConnection(Primitives.of(
            "connectionName", "lite-prod-drop-group", "dbEngine", "sqlite", "databaseName", sqliteFile.toString(), "isProduction", true
        ));
        String countSql = "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name LIKE 'customers_group_%'";

        ExplorerException notConfirmed = assertThrows(ExplorerException.class, () -> dropTables(productionUuid, copyTableNames, false));
        String countAfterRefusal = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();
        DropTablesResultDto dropTablesResultDto = dropTables(productionUuid, copyTableNames, true);
        String countAfterDrop = ((List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN, countSql, 0).getResults().getFirst().get(QueryKeyEnum.ROWS)).getFirst().getFirst();
        ExplorerException withoutTables = assertThrows(ExplorerException.class, () -> dropTables(connectionUuid, List.of(" "), true));

        assertEquals(ExceptionEnum.CODE_PRECONDITION_REQUIRED, notConfirmed.getCode());
        assertEquals("2", countAfterRefusal);
        assertEquals(2, dropTablesResultDto.getDroppedTables());
        assertEquals("DROP TABLE \"customers_group_a\";\nDROP TABLE \"customers_group_b\"", dropTablesResultDto.getDropSql());
        assertEquals("0", countAfterDrop);
        assertEquals(ExceptionEnum.CODE_BAD_REQUEST, withoutTables.getCode());
    }

    /**
     * "Vaciar BD" en un fichero aparte (el de los demas tests se queda como esta): se van las tablas y la vista, el
     * fichero sigue; en produccion pide confirmacion antes.
     */
    @Test
    void testEmptyDatabaseDropsTablesAndViewsAndAsksForConfirmationOnProduction() throws SQLException, IOException {
        Path emptyFile = Path.of("target", "aidbs-it-empty-database.sqlite").toAbsolutePath();
        Files.deleteIfExists(emptyFile);
        Files.createFile(emptyFile);
        String emptyUuid = createConnection(Primitives.of("connectionName", "lite-empty", "dbEngine", "sqlite", "databaseName", emptyFile.toString()));
        String productionUuid = createConnection(Primitives.of(
            "connectionName", "lite-empty-prod", "dbEngine", "sqlite", "databaseName", emptyFile.toString(), "isProduction", true
        ));
        String emptySession = "ctab-lite-empty:query-1";
        execute(emptyUuid, emptySession, MAIN, "CREATE TABLE a_parent (id INTEGER PRIMARY KEY)", 0);
        execute(emptyUuid, emptySession, MAIN, "CREATE TABLE b_child (id INTEGER PRIMARY KEY AUTOINCREMENT, parent_id INTEGER REFERENCES a_parent (id))", 0);
        execute(emptyUuid, emptySession, MAIN, "INSERT INTO a_parent VALUES (1)", 0);
        execute(emptyUuid, emptySession, MAIN, "INSERT INTO b_child (parent_id) VALUES (1)", 0);
        execute(emptyUuid, emptySession, MAIN, "CREATE VIEW v_children AS SELECT * FROM b_child", 0);
        String countSql = "SELECT COUNT(*) FROM sqlite_master WHERE type IN ('table', 'view') AND name NOT LIKE 'sqlite_%'";

        ExplorerException notConfirmed = assertThrows(ExplorerException.class, () -> emptyDatabase(productionUuid, false));
        String countAfterRefusal = getFirstCell(emptyUuid, emptySession, countSql);
        EmptyDatabaseResultDto emptyDatabaseResultDto = emptyDatabase(productionUuid, true);
        String countAfterEmpty = getFirstCell(emptyUuid, emptySession, countSql);

        assertEquals(ExceptionEnum.CODE_PRECONDITION_REQUIRED, notConfirmed.getCode());
        assertEquals("3", countAfterRefusal);
        assertEquals(2, emptyDatabaseResultDto.getDroppedTables());
        assertEquals(1, emptyDatabaseResultDto.getDroppedViews());
        assertEquals("DROP VIEW \"v_children\";\nDROP TABLE \"a_parent\";\nDROP TABLE \"b_child\"", emptyDatabaseResultDto.getEmptySql());
        assertEquals("0", countAfterEmpty);
        assertTrue(Files.exists(emptyFile));
    }

    private static EmptyDatabaseResultDto emptyDatabase(String connectionUuid, boolean isConfirmed) throws SQLException {
        return EmptyDatabaseService.getInstance().invoke(EmptyDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION + ":" + connectionUuid, "databaseName", MAIN, "isConfirmed", isConfirmed
        )));
    }

    private static DropTablesResultDto dropTables(String connectionUuid, List<String> tableNames, boolean isConfirmed) throws SQLException {
        return DropTablesService.getInstance().invoke(DropTablesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION + ":" + connectionUuid, "databaseName", MAIN,
            "tableNames", tableNames, "isConfirmed", isConfirmed
        )));
    }

    private static String truncateTable(String connectionUuid, String tableName, boolean isConfirmed) throws SQLException {
        return TruncateTableService.getInstance().invoke(TruncateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION + ":" + connectionUuid, "databaseName", MAIN,
            "tableName", tableName, "isConfirmed", isConfirmed
        ))).getTruncateSql();
    }

    private static String dropTable(String connectionUuid, String tableName, boolean isConfirmed) throws SQLException {
        return DropTableService.getInstance().invoke(DropTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION + ":" + connectionUuid, "databaseName", MAIN,
            "tableName", tableName, "isConfirmed", isConfirmed
        ))).getDropSql();
    }

    private static void seed(String connectionUuid, String sessionKey) {
        ExecuteQueryResultDto seedResult = execute(connectionUuid, sessionKey, MAIN, """
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY,
                email VARCHAR(100) NOT NULL UNIQUE,
                name TEXT,
                avatar BLOB,
                active BOOLEAN NOT NULL DEFAULT 1
            );
            INSERT INTO customers (email, name, avatar, active) VALUES
                ('ana@x.es', 'Ána', X'CAFEBABE', 1),
                ('bob@y.es', NULL, NULL, 0),
                ('carla@z.es', 'Carla; con ''comillas''', NULL, 1);
            CREATE VIEW v_active AS SELECT id, email FROM customers WHERE active;
            CREATE TRIGGER tr_email BEFORE INSERT ON customers BEGIN
                SELECT 1;
                SELECT 2;
            END;
            CREATE TABLE notes (id INTEGER PRIMARY KEY, txt VARCHAR(50));
            INSERT INTO notes (txt) VALUES ('uno'), ('dos'), ('tres');
            """, 0);
        for (Map<String, Object> result : seedResult.getResults()) {
            org.junit.jupiter.api.Assertions.assertNull(result.get(QueryKeyEnum.ERROR_MESSAGE), String.valueOf(result.get(QueryKeyEnum.ERROR_MESSAGE)));
        }
    }

    private static Map<String, Object> change(String changeType, Map<String, String> keyValues, Map<String, String> newValues) {
        return Primitives.of(
            TableChangeKeyEnum.CHANGE_TYPE, changeType,
            TableChangeKeyEnum.KEY_VALUES, keyValues,
            TableChangeKeyEnum.NEW_VALUES, newValues
        );
    }

    private static int applyChanges(String connectionUuid, String sessionKey, List<Map<String, Object>> changes) throws SQLException {
        return ApplyTableChangesService.getInstance().invoke(ApplyTableChangesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", sessionKey,
            "databaseName", MAIN,
            "tableName", "notes",
            "changes", changes,
            "isConfirmed", false
        ))).getAffectedRows();
    }

    private static String createConnection(Map<String, Object> form) throws IOException {
        return String.valueOf(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(form))
            .getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testCreateTableWithIndexesAndForeignKey() throws SQLException {
        String createdTableName = CreateTableService.getInstance().invoke(CreateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", EXPLORER_SESSION, "databaseName", MAIN,
            "edited", TableDefinitionMother.getOrders("INTEGER", "", "").toPrimitives()
        ))).getTableName();
        execute(connectionUuid, QUERY_SESSION, MAIN, "INSERT INTO orders (customer_id, total) VALUES (NULL, 9.5)", 0);
        List<List<String>> checks = (List<List<String>>) execute(connectionUuid, QUERY_SESSION, MAIN,
            "SELECT (SELECT MAX(id) FROM orders), (SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'ix_orders_customer')", 0
        ).getResults().getFirst().get(QueryKeyEnum.ROWS);
        execute(connectionUuid, QUERY_SESSION, MAIN, "DROP TABLE orders", 0);

        assertEquals("orders", createdTableName);
        assertEquals(List.of("1", "1"), checks.getFirst());
    }

    private static ExecuteQueryResultDto execute(String connectionUuid, String sessionKey, String databaseName, String sql, int maxRows) {
        return ExecuteQueryService.getInstance().invoke(ExecuteQueryDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", sessionKey,
            "databaseName", databaseName,
            "sqlQuery", sql,
            "maxRows", maxRows,
            "isConfirmed", false
        )));
    }

    @SuppressWarnings("unchecked")
    private static String getFirstCell(String connectionUuid, String sessionKey, String sql) {
        ExecuteQueryResultDto result = execute(connectionUuid, sessionKey, MAIN, sql, 0);
        List<List<Object>> rows = (List<List<Object>>) result.getResults().getFirst().get(QueryKeyEnum.ROWS);
        return String.valueOf(rows.getFirst().getFirst());
    }
}
