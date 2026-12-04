package modules.integration;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.application.alterdatabase.AlterDatabaseDto;
import modules.explorer.application.alterdatabasename.AlterDatabaseNameDto;
import modules.explorer.application.createdatabase.CreateDatabaseDto;
import modules.explorer.application.dropdatabase.DropDatabaseDto;
import modules.explorer.application.droptables.DropTablesDto;
import modules.explorer.application.droptables.DropTablesResultDto;
import modules.explorer.application.emptydatabase.EmptyDatabaseDto;
import modules.explorer.application.emptydatabase.EmptyDatabaseResultDto;
import modules.explorer.application.getcreatedatabaseoptions.GetCreateDatabaseOptionsDto;
import modules.explorer.application.getcreatedatabaseoptions.GetCreateDatabaseOptionsResultDto;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsDto;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsResultDto;
import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.truncatetable.TruncateTableDto;
import modules.explorer.application.alterdatabase.AlterDatabaseService;
import modules.explorer.application.alterdatabasename.AlterDatabaseNameService;
import modules.explorer.application.createdatabase.CreateDatabaseService;
import modules.explorer.application.dropdatabase.DropDatabaseService;
import modules.explorer.application.droptables.DropTablesService;
import modules.explorer.application.emptydatabase.EmptyDatabaseService;
import modules.explorer.application.getcreatedatabaseoptions.GetCreateDatabaseOptionsService;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsService;
import modules.explorer.application.listdatabases.ListDatabasesService;
import modules.explorer.application.truncatetable.TruncateTableService;
import modules.explorer.domain.exceptions.ExplorerException;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryResultDto;
import modules.query.application.executequery.ExecuteQueryService;

/**
 * "Crear BD" (make test-mysql): lee las opciones del servidor y crea la BD en MySQL (juego de caracteres y
 * cotejamiento), PostgreSQL (esquema con propietario) y SQL Server (cotejamiento); despues sale en la lista del arbol. Luego
 * "Eliminar BD" la borra (en PostgreSQL con sus tablas; en SQL Server aunque otra sesion este dentro) y una BD de
 * sistema no se deja borrar.
 */
final class CreateDatabaseIntegrationTest extends AbstractTestCase {

    private static final String DATABASE = "jy_create_db_it";
    private static final String RENAMED = "jy_create_db_it_ren";
    private static final String SESSION = "ctab-create-db-it:explorer";

    private static String mysqlUuid;
    private static String pgsqlUuid;
    private static String mssqlUuid;

    @BeforeAll
    static void createConnections() throws IOException {
        String testMysql = System.getenv("AIDBS_TEST_MYSQL");
        Assumptions.assumeTrue(testMysql != null && !testMysql.isBlank(), "AIDBS_TEST_MYSQL not set: create database skipped");
        bootFreshDatabase("CreateDatabaseIntegrationTest");
        String[] mysql = testMysql.split(":", 4);
        mysqlUuid = createConnection(Primitives.of(
            "connectionName", "create-my", "host", mysql[0], "port", mysql[1], "userName", mysql[2], "userPassword", mysql[3]
        ));
        execute(mysqlUuid, "DROP DATABASE IF EXISTS " + DATABASE);
        String testPgsql = System.getenv("AIDBS_TEST_PGSQL");
        if (testPgsql != null && !testPgsql.isBlank()) {
            String[] pgsql = testPgsql.split(":", 4);
            pgsqlUuid = createConnection(Primitives.of(
                "connectionName", "create-pg", "dbEngine", "pgsql", "host", pgsql[0], "port", pgsql[1], "userName", pgsql[2], "userPassword", pgsql[3]
            ));
            execute(pgsqlUuid, "DROP SCHEMA IF EXISTS " + RENAMED + " CASCADE");
            execute(pgsqlUuid, "DROP SCHEMA IF EXISTS " + DATABASE + " CASCADE");
        }
        String testMssql = System.getenv("AIDBS_TEST_MSSQL");
        if (testMssql != null && !testMssql.isBlank()) {
            String[] mssql = testMssql.split(":", 4);
            mssqlUuid = createConnection(Primitives.of(
                "connectionName", "create-ms", "dbEngine", "mssql", "host", mssql[0], "port", mssql[1], "userName", mssql[2], "userPassword", mssql[3]
            ));
            dropMssqlDatabase();
        }
    }

    @AfterAll
    static void dropDatabases() {
        if (mysqlUuid == null) return;
        execute(mysqlUuid, "DROP DATABASE IF EXISTS " + DATABASE);
        if (pgsqlUuid != null) execute(pgsqlUuid, "DROP SCHEMA IF EXISTS " + DATABASE + " CASCADE; DROP SCHEMA IF EXISTS " + RENAMED + " CASCADE");
        if (mssqlUuid != null) dropMssqlDatabase();
        TargetSessionFactory.getInstance().closeAll();
    }

    @Test
    void mysql_creates_the_database_with_its_character_set_and_collation() throws SQLException {
        GetCreateDatabaseOptionsResultDto options = getOptions(mysqlUuid);
        assertTrue(options.getCollationsByCharacterSet().containsKey("latin1"));
        assertFalse(options.getDefaultCharacterSet().isEmpty());

        create(mysqlUuid, Primitives.of("characterSet", "latin1", "collation", "latin1_spanish_ci"));
        assertEquals("latin1_spanish_ci", getFirstCell(mysqlUuid,
            "SELECT DEFAULT_COLLATION_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = '" + DATABASE + "'"));
        assertTrue(getDatabaseNames(mysqlUuid).contains(DATABASE));
        create(mysqlUuid, Primitives.of("isIfNotExists", true));

        drop(mysqlUuid);
        assertFalse(getDatabaseNames(mysqlUuid).contains(DATABASE));
        assertThrows(ExplorerException.class, () -> DropDatabaseService.getInstance().invoke(DropDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", mysqlUuid, "sessionKey", SESSION + "-" + mysqlUuid, "databaseName", "mysql"
        ))));
    }

    @Test
    void postgresql_creates_a_schema_owned_by_the_chosen_role() throws SQLException {
        Assumptions.assumeTrue(pgsqlUuid != null, "AIDBS_TEST_PGSQL not set");
        GetCreateDatabaseOptionsResultDto options = getOptions(pgsqlUuid);
        assertTrue(options.getOwners().contains(options.getDefaultOwner()));

        create(pgsqlUuid, Primitives.of("owner", options.getDefaultOwner()));
        assertEquals(options.getDefaultOwner(), getFirstCell(pgsqlUuid,
            "SELECT pg_get_userbyid(nspowner) FROM pg_namespace WHERE nspname = '" + DATABASE + "'"));
        assertTrue(getDatabaseNames(pgsqlUuid).contains(DATABASE));

        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".t (id int)");
        drop(pgsqlUuid);
        assertFalse(getDatabaseNames(pgsqlUuid).contains(DATABASE));
    }

    @Test
    void sql_server_creates_the_database_with_its_collation() throws SQLException {
        Assumptions.assumeTrue(mssqlUuid != null, "AIDBS_TEST_MSSQL not set");
        GetCreateDatabaseOptionsResultDto options = getOptions(mssqlUuid);
        assertTrue(options.getCollations().contains("Latin1_General_CI_AS"));

        create(mssqlUuid, Primitives.of("collation", "Latin1_General_CI_AS"));
        assertEquals("Latin1_General_CI_AS", getFirstCell(mssqlUuid,
            "SELECT collation_name FROM sys.databases WHERE name = '" + DATABASE + "'"));
        create(mssqlUuid, Primitives.of("isIfNotExists", true));

        execute(mssqlUuid, "USE " + DATABASE);
        drop(mssqlUuid);
        assertFalse(getDatabaseNames(mssqlUuid).contains(DATABASE));
    }

    /**
     * Punto 7: en PostgreSQL "Renombrar BD" es ALTER SCHEMA ... RENAME TO, con sus tablas dentro; un esquema de sistema
     * no se deja.
     */
    @Test
    void postgresql_renames_the_schema_with_its_tables() throws SQLException {
        Assumptions.assumeTrue(pgsqlUuid != null, "AIDBS_TEST_PGSQL not set");
        create(pgsqlUuid, Primitives.of());
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".t (id int); INSERT INTO " + DATABASE + ".t VALUES (7)");

        rename(pgsqlUuid, DATABASE, RENAMED);

        List<String> databaseNames = getDatabaseNames(pgsqlUuid);
        assertTrue(databaseNames.contains(RENAMED));
        assertFalse(databaseNames.contains(DATABASE));
        assertEquals("7", getFirstCell(pgsqlUuid, "SELECT id FROM " + RENAMED + ".t"));
        assertThrows(ExplorerException.class, () -> rename(pgsqlUuid, "pg_catalog", "jy_nope"));
        execute(pgsqlUuid, "DROP SCHEMA IF EXISTS " + RENAMED + " CASCADE");
    }

    /**
     * Punto 7: en SQL Server MODIFY NAME, aunque otra sesion este dentro (se la echa como al borrar) y la BD queda en
     * MULTI_USER.
     */
    @Test
    void sql_server_renames_the_database_even_with_a_session_inside() throws SQLException {
        Assumptions.assumeTrue(mssqlUuid != null, "AIDBS_TEST_MSSQL not set");
        create(mssqlUuid, Primitives.of());
        execute(mssqlUuid, "USE " + DATABASE);

        rename(mssqlUuid, DATABASE, RENAMED);

        List<String> databaseNames = getDatabaseNames(mssqlUuid);
        assertTrue(databaseNames.contains(RENAMED));
        assertFalse(databaseNames.contains(DATABASE));
        assertEquals("MULTI_USER", getFirstCell(mssqlUuid, "SELECT user_access_desc FROM sys.databases WHERE name = '" + RENAMED + "'"));
        assertThrows(ExplorerException.class, () -> rename(mysqlUuid, "jy_any", "jy_other"));
        dropMssqlDatabase();
    }

    /**
     * "Vaciar BD": se van las vistas y las tablas aunque tengan FK entre ellas (la referenciada va antes por orden
     * alfabetico) y la BD se queda; una BD de sistema no se deja vaciar.
     */
    @Test
    void mysql_empties_the_database_and_keeps_it() throws SQLException {
        create(mysqlUuid, Primitives.of());
        execute(mysqlUuid, "CREATE TABLE " + DATABASE + ".a_parent (id INT PRIMARY KEY)");
        execute(mysqlUuid, "CREATE TABLE " + DATABASE + ".b_child (id INT PRIMARY KEY, parent_id INT, FOREIGN KEY (parent_id) REFERENCES " + DATABASE + ".a_parent (id))");
        execute(mysqlUuid, "INSERT INTO " + DATABASE + ".a_parent VALUES (1)");
        execute(mysqlUuid, "INSERT INTO " + DATABASE + ".b_child VALUES (1, 1)");
        execute(mysqlUuid, "CREATE VIEW " + DATABASE + ".v_children AS SELECT * FROM " + DATABASE + ".b_child");

        EmptyDatabaseResultDto emptyDatabaseResultDto = empty(mysqlUuid, DATABASE);

        assertEquals(2, emptyDatabaseResultDto.getDroppedTables());
        assertEquals(1, emptyDatabaseResultDto.getDroppedViews());
        assertEquals("0", getFirstCell(mysqlUuid, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = '" + DATABASE + "'"));
        assertEquals("1", getFirstCell(mysqlUuid, "SELECT @@FOREIGN_KEY_CHECKS"));
        assertTrue(getDatabaseNames(mysqlUuid).contains(DATABASE));
        assertEquals("", empty(mysqlUuid, DATABASE).getEmptySql());
        assertThrows(ExplorerException.class, () -> empty(mysqlUuid, "mysql"));
        drop(mysqlUuid);
    }

    @Test
    void postgresql_empties_the_schema_and_keeps_it() throws SQLException {
        Assumptions.assumeTrue(pgsqlUuid != null, "AIDBS_TEST_PGSQL not set");
        create(pgsqlUuid, Primitives.of());
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".a_parent (id int PRIMARY KEY)");
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".b_child (id int PRIMARY KEY, parent_id int REFERENCES " + DATABASE + ".a_parent (id))");
        execute(pgsqlUuid, "INSERT INTO " + DATABASE + ".a_parent VALUES (1); INSERT INTO " + DATABASE + ".b_child VALUES (1, 1)");
        execute(pgsqlUuid, "CREATE VIEW " + DATABASE + ".v_children AS SELECT * FROM " + DATABASE + ".b_child");

        EmptyDatabaseResultDto emptyDatabaseResultDto = empty(pgsqlUuid, DATABASE);

        assertEquals(2, emptyDatabaseResultDto.getDroppedTables());
        assertEquals(1, emptyDatabaseResultDto.getDroppedViews());
        assertEquals("0", getFirstCell(pgsqlUuid, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '" + DATABASE + "'"));
        assertTrue(getDatabaseNames(pgsqlUuid).contains(DATABASE));
        assertThrows(ExplorerException.class, () -> empty(pgsqlUuid, "pg_catalog"));
        drop(pgsqlUuid);
    }

    @Test
    void sql_server_empties_the_database_and_keeps_it() throws SQLException {
        Assumptions.assumeTrue(mssqlUuid != null, "AIDBS_TEST_MSSQL not set");
        create(mssqlUuid, Primitives.of());
        execute(mssqlUuid, "CREATE TABLE " + DATABASE + ".dbo.a_parent (id INT PRIMARY KEY)");
        execute(mssqlUuid, "CREATE TABLE " + DATABASE + ".dbo.b_child (id INT PRIMARY KEY, parent_id INT REFERENCES " + DATABASE + ".dbo.a_parent (id))");
        execute(mssqlUuid, "INSERT INTO " + DATABASE + ".dbo.a_parent VALUES (1); INSERT INTO " + DATABASE + ".dbo.b_child VALUES (1, 1)");
        execute(mssqlUuid, "EXEC " + DATABASE + ".sys.sp_executesql N'CREATE VIEW dbo.v_children AS SELECT id, parent_id FROM dbo.b_child'");

        EmptyDatabaseResultDto emptyDatabaseResultDto = empty(mssqlUuid, DATABASE);

        assertEquals(2, emptyDatabaseResultDto.getDroppedTables());
        assertEquals(1, emptyDatabaseResultDto.getDroppedViews());
        assertEquals("0", getFirstCell(mssqlUuid, "SELECT COUNT(*) FROM " + DATABASE + ".INFORMATION_SCHEMA.TABLES"));
        assertTrue(getDatabaseNames(mssqlUuid).contains(DATABASE));
        assertThrows(ExplorerException.class, () -> empty(mssqlUuid, "master"));
        dropMssqlDatabase();
    }

    /**
     * "Alterar BD" en PostgreSQL: el propietario y el comentario del esquema, y se vuelven a leer.
     */
    @Test
    void postgresql_alters_the_owner_and_the_comment_of_the_schema() throws SQLException {
        Assumptions.assumeTrue(pgsqlUuid != null, "AIDBS_TEST_PGSQL not set");
        create(pgsqlUuid, Primitives.of());
        execute(pgsqlUuid, "DROP ROLE IF EXISTS jy_alter_owner; CREATE ROLE jy_alter_owner");
        GetDatabaseOptionsResultDto optionsResult = getDatabaseOptions(pgsqlUuid);
        DatabaseOptionsEntity original = DatabaseOptionsEntity.fromPrimitives(optionsResult.getDatabaseOptions());

        String alterSql = alter(pgsqlUuid, original, original.withEdited("", "", false, false, "it's the schema", "jy_alter_owner"));
        DatabaseOptionsEntity altered = DatabaseOptionsEntity.fromPrimitives(getDatabaseOptions(pgsqlUuid).getDatabaseOptions());

        assertTrue(optionsResult.getOwners().contains("jy_alter_owner"));
        assertTrue(original.isOwnerSupported());
        assertFalse(original.isCollationSupported());
        assertEquals("ALTER SCHEMA \"" + DATABASE + "\" OWNER TO \"jy_alter_owner\";\nCOMMENT ON SCHEMA \"" + DATABASE + "\" IS 'it''s the schema'", alterSql);
        assertEquals("jy_alter_owner", altered.owner());
        assertEquals("it's the schema", altered.comment());
        assertThrows(ExplorerException.class, () -> alter(pgsqlUuid, altered, altered));
        drop(pgsqlUuid);
        execute(pgsqlUuid, "DROP ROLE IF EXISTS jy_alter_owner");
    }

    /**
     * "Alterar BD" en SQL Server: cotejamiento y solo lectura aunque otra sesion este dentro; la BD queda en MULTI_USER.
     */
    @Test
    void sql_server_alters_the_collation_and_read_only() throws SQLException {
        Assumptions.assumeTrue(mssqlUuid != null, "AIDBS_TEST_MSSQL not set");
        create(mssqlUuid, Primitives.of("collation", "SQL_Latin1_General_CP1_CI_AS"));
        execute(mssqlUuid, "USE " + DATABASE);
        GetDatabaseOptionsResultDto optionsResult = getDatabaseOptions(mssqlUuid);
        DatabaseOptionsEntity original = DatabaseOptionsEntity.fromPrimitives(optionsResult.getDatabaseOptions());

        alter(mssqlUuid, original, original.withEdited("", "Modern_Spanish_CI_AS", false, true, "", ""));
        DatabaseOptionsEntity altered = DatabaseOptionsEntity.fromPrimitives(getDatabaseOptions(mssqlUuid).getDatabaseOptions());
        alter(mssqlUuid, altered, altered.withEdited("", "Modern_Spanish_CI_AS", false, false, "", ""));
        DatabaseOptionsEntity writable = DatabaseOptionsEntity.fromPrimitives(getDatabaseOptions(mssqlUuid).getDatabaseOptions());

        assertTrue(optionsResult.getCollationsByCharacterSet().get("").contains("Modern_Spanish_CI_AS"));
        assertEquals("SQL_Latin1_General_CP1_CI_AS", original.collation());
        assertFalse(original.isReadOnly());
        assertEquals("Modern_Spanish_CI_AS", altered.collation());
        assertTrue(altered.isReadOnly());
        assertFalse(writable.isReadOnly());
        assertEquals("MULTI_USER", getFirstCell(mssqlUuid, "SELECT user_access_desc FROM sys.databases WHERE name = '" + DATABASE + "'"));
        dropMssqlDatabase();
    }

    /**
     * "Vaciar tabla" y "Eliminar tablas" en MySQL: TRUNCATE deja la tabla sin filas y un DROP de varias tablas
     * referenciadas entre si (FK mutua) las borra todas de una vez; la otra tabla se queda.
     */
    @Test
    void mysql_truncates_a_table_and_drops_several_tables_with_mutual_foreign_keys() throws SQLException {
        create(mysqlUuid, Primitives.of());
        execute(mysqlUuid, "CREATE TABLE " + DATABASE + ".t_rows (id INT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(20))");
        execute(mysqlUuid, "INSERT INTO " + DATABASE + ".t_rows (name) VALUES ('a'), ('b')");
        execute(mysqlUuid, "CREATE TABLE " + DATABASE + ".a_loop (id INT PRIMARY KEY, b_id INT)");
        execute(mysqlUuid, "CREATE TABLE " + DATABASE + ".b_loop (id INT PRIMARY KEY, a_id INT)");
        execute(mysqlUuid, "ALTER TABLE " + DATABASE + ".a_loop ADD CONSTRAINT fk_a_b FOREIGN KEY (b_id) REFERENCES " + DATABASE + ".b_loop (id)");
        execute(mysqlUuid, "ALTER TABLE " + DATABASE + ".b_loop ADD CONSTRAINT fk_b_a FOREIGN KEY (a_id) REFERENCES " + DATABASE + ".a_loop (id)");

        String truncateSql = truncateTable(mysqlUuid, "t_rows");
        DropTablesResultDto dropTablesResultDto = dropTables(mysqlUuid, List.of("a_loop", "b_loop"));

        assertEquals("TRUNCATE TABLE `" + DATABASE + "`.`t_rows`", truncateSql);
        assertEquals("0", getFirstCell(mysqlUuid, "SELECT COUNT(*) FROM " + DATABASE + ".t_rows"));
        assertEquals(2, dropTablesResultDto.getDroppedTables());
        assertEquals("1", getFirstCell(mysqlUuid, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = '" + DATABASE + "'"));
        drop(mysqlUuid);
    }

    @Test
    void postgresql_truncates_a_table_and_drops_several_tables_with_mutual_foreign_keys() throws SQLException {
        Assumptions.assumeTrue(pgsqlUuid != null, "AIDBS_TEST_PGSQL not set");
        create(pgsqlUuid, Primitives.of());
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".t_rows (id serial PRIMARY KEY, name varchar(20))");
        execute(pgsqlUuid, "INSERT INTO " + DATABASE + ".t_rows (name) VALUES ('a'), ('b')");
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".a_loop (id int PRIMARY KEY, b_id int)");
        execute(pgsqlUuid, "CREATE TABLE " + DATABASE + ".b_loop (id int PRIMARY KEY, a_id int)");
        execute(pgsqlUuid, "ALTER TABLE " + DATABASE + ".a_loop ADD CONSTRAINT fk_a_b FOREIGN KEY (b_id) REFERENCES " + DATABASE + ".b_loop (id)");
        execute(pgsqlUuid, "ALTER TABLE " + DATABASE + ".b_loop ADD CONSTRAINT fk_b_a FOREIGN KEY (a_id) REFERENCES " + DATABASE + ".a_loop (id)");

        String truncateSql = truncateTable(pgsqlUuid, "t_rows");
        DropTablesResultDto dropTablesResultDto = dropTables(pgsqlUuid, List.of("a_loop", "b_loop"));

        assertEquals("TRUNCATE TABLE \"" + DATABASE + "\".\"t_rows\" RESTART IDENTITY", truncateSql);
        assertEquals("0", getFirstCell(pgsqlUuid, "SELECT COUNT(*) FROM " + DATABASE + ".t_rows"));
        assertEquals(2, dropTablesResultDto.getDroppedTables());
        assertEquals("1", getFirstCell(pgsqlUuid, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '" + DATABASE + "'"));
        drop(pgsqlUuid);
    }

    @Test
    void sql_server_truncates_a_table_and_drops_several_tables_with_mutual_foreign_keys() throws SQLException {
        Assumptions.assumeTrue(mssqlUuid != null, "AIDBS_TEST_MSSQL not set");
        create(mssqlUuid, Primitives.of());
        execute(mssqlUuid, "CREATE TABLE " + DATABASE + ".dbo.t_rows (id INT IDENTITY PRIMARY KEY, name VARCHAR(20))");
        execute(mssqlUuid, "INSERT INTO " + DATABASE + ".dbo.t_rows (name) VALUES ('a'), ('b')");
        execute(mssqlUuid, "CREATE TABLE " + DATABASE + ".dbo.a_loop (id INT PRIMARY KEY, b_id INT)");
        execute(mssqlUuid, "CREATE TABLE " + DATABASE + ".dbo.b_loop (id INT PRIMARY KEY, a_id INT)");
        execute(mssqlUuid, "ALTER TABLE " + DATABASE + ".dbo.a_loop ADD CONSTRAINT fk_a_b FOREIGN KEY (b_id) REFERENCES " + DATABASE + ".dbo.b_loop (id)");
        execute(mssqlUuid, "ALTER TABLE " + DATABASE + ".dbo.b_loop ADD CONSTRAINT fk_b_a FOREIGN KEY (a_id) REFERENCES " + DATABASE + ".dbo.a_loop (id)");

        String truncateSql = truncateTable(mssqlUuid, "t_rows");
        DropTablesResultDto dropTablesResultDto = dropTables(mssqlUuid, List.of("a_loop", "b_loop"));

        assertEquals("TRUNCATE TABLE [" + DATABASE + "].[dbo].[t_rows]", truncateSql);
        assertEquals("0", getFirstCell(mssqlUuid, "SELECT COUNT(*) FROM " + DATABASE + ".dbo.t_rows"));
        assertEquals(2, dropTablesResultDto.getDroppedTables());
        assertEquals("1", getFirstCell(mssqlUuid, "SELECT COUNT(*) FROM " + DATABASE + ".INFORMATION_SCHEMA.TABLES"));
        dropMssqlDatabase();
    }

    private static String truncateTable(String connectionUuid, String tableName) throws SQLException {
        return TruncateTableService.getInstance().invoke(TruncateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", DATABASE, "tableName", tableName
        ))).getTruncateSql();
    }

    private static DropTablesResultDto dropTables(String connectionUuid, List<String> tableNames) throws SQLException {
        return DropTablesService.getInstance().invoke(DropTablesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", DATABASE, "tableNames", tableNames
        )));
    }

    private static GetDatabaseOptionsResultDto getDatabaseOptions(String connectionUuid) throws SQLException {
        return GetDatabaseOptionsService.getInstance().invoke(GetDatabaseOptionsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", DATABASE
        )));
    }

    private static String alter(String connectionUuid, DatabaseOptionsEntity original, DatabaseOptionsEntity edited) throws SQLException {
        return AlterDatabaseService.getInstance().invoke(AlterDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "original", original.toPrimitives(), "edited", edited.toPrimitives()
        ))).getAlterSql();
    }

    private static EmptyDatabaseResultDto empty(String connectionUuid, String databaseName) throws SQLException {
        return EmptyDatabaseService.getInstance().invoke(EmptyDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", databaseName
        )));
    }

    private static void rename(String connectionUuid, String databaseName, String newDatabaseName) throws SQLException {
        AlterDatabaseNameService.getInstance().invoke(AlterDatabaseNameDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", databaseName, "newDatabaseName", newDatabaseName
        )));
    }

    private static GetCreateDatabaseOptionsResultDto getOptions(String connectionUuid) throws SQLException {
        return GetCreateDatabaseOptionsService.getInstance().invoke(GetCreateDatabaseOptionsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid
        )));
    }

    private static void create(String connectionUuid, Map<String, Object> options) throws SQLException {
        CreateDatabaseService.getInstance().invoke(CreateDatabaseDto.fromPrimitives(Primitives.merge(options, Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", DATABASE
        ))));
    }

    private static void drop(String connectionUuid) throws SQLException {
        DropDatabaseService.getInstance().invoke(DropDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid, "databaseName", DATABASE
        )));
    }

    private static List<String> getDatabaseNames(String connectionUuid) throws SQLException {
        return ListDatabasesService.getInstance().invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION + "-" + connectionUuid
        ))).getDatabaseNames();
    }

    private static void dropMssqlDatabase() {
        for (String databaseName : List.of(DATABASE, RENAMED)) {
            execute(mssqlUuid, "IF DB_ID('" + databaseName + "') IS NOT NULL BEGIN ALTER DATABASE " + databaseName
                + " SET SINGLE_USER WITH ROLLBACK IMMEDIATE; DROP DATABASE " + databaseName + "; END");
        }
    }

    private static String createConnection(Map<String, Object> form) throws IOException {
        return String.valueOf(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(form)).getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    @SuppressWarnings("unchecked")
    private static String getFirstCell(String connectionUuid, String sql) {
        ExecuteQueryResultDto result = execute(connectionUuid, sql);
        Object errorMessage = result.getResults().getFirst().get(QueryKeyEnum.ERROR_MESSAGE);
        org.junit.jupiter.api.Assertions.assertNull(errorMessage, String.valueOf(errorMessage));
        List<List<Object>> rows = (List<List<Object>>) result.getResults().getFirst().get(QueryKeyEnum.ROWS);
        return rows.isEmpty() ? null : String.valueOf(rows.getFirst().getFirst());
    }

    private static ExecuteQueryResultDto execute(String connectionUuid, String sql) {
        return ExecuteQueryService.getInstance().invoke(ExecuteQueryDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", SESSION + "-query-" + connectionUuid,
            "databaseName", "",
            "sqlQuery", sql,
            "maxRows", 0,
            "isConfirmed", true
        )));
    }
}
