package modules.explorer.domain.enums;

/**
 * Las claves de lo que devuelve el arbol: columnas de information_schema en snake_case.
 */
public final class ExplorerKeyEnum {

    public static final String DATABASE_NAME = "database_name";
    public static final String TABLES = "tables";
    public static final String VIEWS = "views";
    public static final String MATERIALIZED_VIEWS = "materializedViews";
    public static final String FOREIGN_TABLES = "foreignTables";
    public static final String PROCEDURES = "procedures";
    public static final String FUNCTIONS = "functions";
    public static final String TRIGGERS = "triggers";
    public static final String COLUMN_NAME = "column_name";
    public static final String COLUMN_TYPE = "column_type";
    public static final String IS_NULLABLE = "is_nullable";
    public static final String COLUMN_KEY = "column_key";
    public static final String DATA_TYPE = "data_type";
    public static final String EXTRA = "extra";
    public static final String INDEX_NAME = "index_name";
    public static final String INDEX_TYPE = "index_type";
    public static final String NON_UNIQUE = "non_unique";
    public static final String TABLE_ROWS = "table_rows";
    public static final String TABLE_TYPE = "table_type";

    // valores de MySQL que los repositorios de los demas motores imitan: tipo de tabla, column_key e indice de la PK
    public static final String TABLE_TYPE_VIEW = "VIEW";
    public static final String TABLE_TYPE_BASE_TABLE = "BASE TABLE";
    public static final String COLUMN_KEY_PRIMARY = "PRI";
    public static final String COLUMN_KEY_UNIQUE = "UNI";
    public static final String PRIMARY_INDEX_NAME = "PRIMARY";

    // el juego de caracteres y la collation por defecto del servidor (DatabaseOptionsReaderMysqlRepository)
    public static final String CHARACTER_SET = "characterSet";
    public static final String COLLATION = "collation";

    // claves de los DTO de los casos de uso (DB_NAME: la BD en los DTO; DATABASE_NAME es la columna de las filas)
    public static final String CONNECTION_UUID = "connectionUuid";
    public static final String SESSION_KEY = "sessionKey";
    public static final String DB_NAME = "databaseName";
    public static final String TABLE_NAME = "tableName";
    public static final String TABLE_NAMES = "tableNames";
    public static final String COPY_TABLE_NAME = "copyTableName";
    public static final String NEW_TABLE_NAME = "newTableName";
    public static final String NEW_DATABASE_NAME = "newDatabaseName";
    // la columna a renombrar en los DTO (COLUMN_NAME es la columna de las filas de information_schema)
    public static final String OLD_COLUMN_NAME = "columnName";
    public static final String NEW_COLUMN_NAME = "newColumnName";
    public static final String IS_CONFIRMED = "isConfirmed";
    public static final String DROPPED_TABLES = "droppedTables";
    public static final String DROPPED_VIEWS = "droppedViews";
    public static final String DROP_SQL = "dropSql";
    public static final String EMPTY_SQL = "emptySql";
    public static final String TRUNCATE_SQL = "truncateSql";
    public static final String ALTER_SQL = "alterSql";
    public static final String ORIGINAL = "original";
    public static final String EDITED = "edited";
    public static final String DATABASE_OPTIONS = "databaseOptions";
    public static final String COLLATIONS_BY_CHARACTER_SET = "collationsByCharacterSet";
    public static final String OWNERS = "owners";

    // las opciones de una BD (DatabaseOptionsEntity), junto a CHARACTER_SET y COLLATION
    public static final String IS_CHARACTER_SET_SUPPORTED = "isCharacterSetSupported";
    public static final String IS_COLLATION_SUPPORTED = "isCollationSupported";
    public static final String IS_ENCRYPTION_SUPPORTED = "isEncryptionSupported";
    public static final String IS_ENCRYPTED = "isEncrypted";
    public static final String IS_READ_ONLY_SUPPORTED = "isReadOnlySupported";
    public static final String IS_READ_ONLY = "isReadOnly";
    public static final String IS_COMMENT_SUPPORTED = "isCommentSupported";
    public static final String COMMENT = "comment";
    public static final String IS_OWNER_SUPPORTED = "isOwnerSupported";
    public static final String OWNER = "owner";
    // SQL Server no tiene juegos de caracteres: todos sus cotejamientos van bajo este juego (sin juego)
    public static final String NO_CHARACTER_SET = "";

    private ExplorerKeyEnum() {
    }
}
