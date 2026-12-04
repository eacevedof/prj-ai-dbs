package modules.explorer.infrastructure.repositories;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.repositories.AbstractJdbcRepository;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;

/**
 * Lo que leen el "Create Database" y el "Alter Database" de PostgreSQL (un esquema): los roles que pueden ser su
 * propietario, el rol actual y las opciones del esquema.
 */
public final class DatabaseOptionsReaderPgsqlRepository extends AbstractJdbcRepository implements InterfaceDatabaseOptionsReaderRepository {

    private DatabaseOptionsReaderPgsqlRepository(Connection pdo) {
        super(pdo, SqlDialect.PGSQL);
    }

    public static DatabaseOptionsReaderPgsqlRepository getInstance(Connection pdo) {
        return new DatabaseOptionsReaderPgsqlRepository(pdo);
    }

    /**
     * El esquema (la "BD" del arbol) con su propietario y su comentario; null si no existe.
     */
    @Override
    public DatabaseOptionsEntity getDatabaseOptions(String schemaName) throws SQLException {
        List<Map<String, Object>> rows = query("""
            -- getDatabaseOptions
            SELECT pg_catalog.pg_get_userbyid(n.nspowner) AS owner_name,
            COALESCE(pg_catalog.obj_description(n.oid, 'pg_namespace'), '') AS schema_comment
            FROM pg_catalog.pg_namespace n
            WHERE 1=1
            AND n.nspname = ?
            """, schemaName);
        if (rows.isEmpty()) return null;
        Map<String, Object> row = rows.getFirst();
        return DatabaseOptionsEntity.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.DB_NAME, schemaName,
            ExplorerKeyEnum.IS_COMMENT_SUPPORTED, true,
            ExplorerKeyEnum.COMMENT, getTrimmedString(row.get("schema_comment")),
            ExplorerKeyEnum.IS_OWNER_SUPPORTED, true,
            ExplorerKeyEnum.OWNER, getTrimmedString(row.get("owner_name"))
        ));
    }

    /**
     * Los roles sin los internos (pg_*).
     */
    public List<String> getRoleNames() throws SQLException {
        List<String> roleNames = new ArrayList<>();
        for (Map<String, Object> row : query("""
            -- getRoleNames
            SELECT rolname AS role_name
            FROM pg_catalog.pg_roles
            WHERE 1=1
            AND rolname NOT LIKE 'pg\\_%'
            ORDER BY rolname
            """)) {
            roleNames.add(getTrimmedString(row.get("role_name")));
        }
        return roleNames;
    }

    public String getCurrentRole() throws SQLException {
        return getTrimmedString(query("""
            -- getCurrentRole
            SELECT current_user AS role_name
            """).getFirst().get("role_name"));
    }

    @Override
    public Map<String, Object> getDatabaseOptionsChoices() throws SQLException {
        return Primitives.of(ExplorerKeyEnum.OWNERS, getRoleNames());
    }
}
