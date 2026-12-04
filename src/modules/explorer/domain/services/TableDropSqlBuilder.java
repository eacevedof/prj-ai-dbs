package modules.explorer.domain.services;

import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;

/**
 * "Eliminar tabla" del arbol (y deshacer una copia a medias de "Duplicar tabla"): DROP TABLE con la BD delante,
 * entrecomillado segun el motor. Varias tablas a la vez van en una sola sentencia (en SQL Server, tras soltar las FK entre ellas),
 * salvo en SQLite, que solo admite una tabla por DROP.
 */
public final class TableDropSqlBuilder {

    private final String dbEngine;
    private final SqlIdentifierQuoter sqlIdentifierQuoter;

    private TableDropSqlBuilder(String dbEngine) {
        this.dbEngine = dbEngine;
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(dbEngine);
    }

    public static TableDropSqlBuilder getInstance(String dbEngine) {
        return new TableDropSqlBuilder(dbEngine);
    }

    public String getDropSql(String databaseName, String tableName) {
        return getDropSql(databaseName, tableName, false);
    }

    /**
     * En PostgreSQL una tabla foranea (relkind 'f') no se borra con DROP TABLE sino con DROP FOREIGN TABLE.
     */
    public String getDropSql(String databaseName, String tableName, boolean isForeignTable) {
        String dropKeyword = isForeignTable && SqlDialect.PGSQL.equals(dbEngine) ? "DROP FOREIGN TABLE " : "DROP TABLE ";
        return dropKeyword + sqlIdentifierQuoter.getQuoted(databaseName, tableName);
    }

    /**
     * Vacio si no hay tablas. En SQL Server un DROP de varias va de izquierda a derecha y falla si una tabla esta
     * referenciada por otra de la lista: antes se sueltan las FK que unen las tablas elegidas entre si. En PostgreSQL las
     * tablas foraneas (foreignTableNames, incluidas en tableNames) van en su propio DROP FOREIGN TABLE, tras las demas.
     */
    public List<String> getDropStatements(String databaseName, List<String> tableNames, List<String> foreignTableNames) {
        List<String> foreignNames = SqlDialect.PGSQL.equals(dbEngine) ? foreignTableNames : List.of();
        List<String> plainTableNames = new ArrayList<>(tableNames);
        plainTableNames.removeAll(foreignNames);
        List<String> dropStatements = new ArrayList<>(getPlainDropStatements(databaseName, plainTableNames));
        List<String> presentForeignNames = new ArrayList<>(foreignNames);
        presentForeignNames.retainAll(tableNames);
        if (!presentForeignNames.isEmpty()) {
            dropStatements.add("DROP FOREIGN TABLE " + getQuotedNames(databaseName, presentForeignNames));
        }
        return dropStatements;
    }

    private List<String> getPlainDropStatements(String databaseName, List<String> tableNames) {
        if (tableNames.isEmpty()) return List.of();
        String quotedTables = getQuotedNames(databaseName, tableNames);
        if (SqlDialect.MSSQL.equals(dbEngine) && tableNames.size() > 1) {
            MssqlScriptBuilder mssqlScriptBuilder = MssqlScriptBuilder.getInstance();
            return List.of(mssqlScriptBuilder.getInDatabase(databaseName, mssqlScriptBuilder.getDropForeignKeysBetween(tableNames)), "DROP TABLE " + quotedTables);
        }
        if (!SqlDialect.SQLITE.equals(dbEngine)) return List.of("DROP TABLE " + quotedTables);
        List<String> dropStatements = new ArrayList<>();
        for (String tableName : tableNames) dropStatements.add("DROP TABLE " + sqlIdentifierQuoter.getQuoted(databaseName, tableName));
        return dropStatements;
    }

    private String getQuotedNames(String databaseName, List<String> tableNames) {
        List<String> quotedTables = new ArrayList<>();
        for (String tableName : tableNames) quotedTables.add(sqlIdentifierQuoter.getQuoted(databaseName, tableName));
        return String.join(", ", quotedTables);
    }
}
