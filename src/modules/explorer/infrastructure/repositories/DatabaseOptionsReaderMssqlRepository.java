package modules.explorer.infrastructure.repositories;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.repositories.AbstractJdbcRepository;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;

/**
 * Lo que leen el "Create Database" y el "Alter Database" de SQL Server: los cotejamientos, el del servidor (el que
 * toma una BD nueva) y las opciones de una BD.
 */
public final class DatabaseOptionsReaderMssqlRepository extends AbstractJdbcRepository implements InterfaceDatabaseOptionsReaderRepository {

    private DatabaseOptionsReaderMssqlRepository(Connection pdo) {
        super(pdo, SqlDialect.MSSQL);
    }

    public static DatabaseOptionsReaderMssqlRepository getInstance(Connection pdo) {
        return new DatabaseOptionsReaderMssqlRepository(pdo);
    }

    /**
     * La BD con su cotejamiento y si esta en solo lectura; null si no existe.
     */
    @Override
    public DatabaseOptionsEntity getDatabaseOptions(String databaseName) throws SQLException {
        List<Map<String, Object>> rows = query("""
            -- getDatabaseOptions
            SELECT collation_name, CAST(is_read_only AS int) AS is_read_only
            FROM sys.databases
            WHERE 1=1
            AND name = ?
            """, databaseName);
        if (rows.isEmpty()) return null;
        Map<String, Object> row = rows.getFirst();
        return DatabaseOptionsEntity.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.DB_NAME, databaseName,
            ExplorerKeyEnum.IS_COLLATION_SUPPORTED, true,
            ExplorerKeyEnum.COLLATION, getTrimmedString(row.get("collation_name")),
            ExplorerKeyEnum.IS_READ_ONLY_SUPPORTED, true,
            ExplorerKeyEnum.IS_READ_ONLY, getBool(row.get("is_read_only"))
        ));
    }

    public List<String> getCollationNames() throws SQLException {
        List<String> collationNames = new ArrayList<>();
        for (Map<String, Object> row : query("""
            -- getCollationNames
            SELECT name AS collation_name
            FROM sys.fn_helpcollations()
            ORDER BY name
            """)) {
            collationNames.add(getTrimmedString(row.get("collation_name")));
        }
        return collationNames;
    }

    public String getServerCollation() throws SQLException {
        return getTrimmedString(query("""
            -- getServerCollation
            SELECT CAST(SERVERPROPERTY('Collation') AS nvarchar(128)) AS collation_name
            """).getFirst().get("collation_name"));
    }

    /**
     * SQL Server no tiene juegos de caracteres: todos sus cotejamientos van bajo el juego "" (sin juego).
     */
    @Override
    public Map<String, Object> getDatabaseOptionsChoices() throws SQLException {
        return Primitives.of(ExplorerKeyEnum.COLLATIONS_BY_CHARACTER_SET, Primitives.of(ExplorerKeyEnum.NO_CHARACTER_SET, getCollationNames()));
    }
}
