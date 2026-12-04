package modules.aichat.domain.enums;

/**
 * Las descripciones que lee el modelo en el esquema de herramientas (function calling): de cada herramienta y de cada
 * parametro. En ingles: son para el modelo, no texto de la interfaz (no pasan por los .po).
 */
public final class AiToolDescriptionEnum {

    public static final String LIST_CONNECTIONS = "Lists the database connections you may query: id, name, engine, production flag, default database.";
    public static final String LIST_DATABASES = "Lists databases of a SQL connection (in PostgreSQL these are schemas; in SQLite usually \"main\").";
    public static final String LIST_TABLES = "Lists tables and views of a database.";
    public static final String DESCRIBE_TABLE = "Lists columns of a table: name, type, nullable, key, extra.";
    public static final String RUN_SQL = "Runs ONE SQL statement. Reads (SELECT, SHOW, DESCRIBE, EXPLAIN, WITH...SELECT) run at once and return at most "
        + "the row limit stated in the system prompt. Writes (INSERT, UPDATE, DELETE, DDL...) run only if the user "
        + "allows them (see the write column of the connection); they return the affected rows. Use the SQL "
        + "dialect of the connection engine. database may be \"\" to use the connection default.";

    public static final String RUN_COMMAND = "Runs ONE command on a Redis or MongoDB connection (run_sql is for SQL ones). Redis: a command line as in redis-cli; use SCAN, not KEYS, "
        + "and always a COUNT or range. MongoDB: a mongosh expression such as show dbs, show collections, db.coll.find({}).limit(10), "
        + "db.coll.countDocuments({}) or db.coll.aggregate([...]). Reads run at once; writes (SET, DEL, FLUSHDB, insertOne, updateMany, drop...) "
        + "run only if the user allows them. database: a Redis database index (\"0\") or a MongoDB database name; \"\" for the connection default.";

    public static final String PARAM_CONNECTION_ID = "Connection id from list_connections";
    public static final String PARAM_DATABASE = "Database or schema name from list_databases; \"\" for the connection default";
    public static final String PARAM_TABLE = "Table or view name from list_tables";
    public static final String PARAM_SQL = "One SQL statement in the dialect of the connection";
    public static final String PARAM_COMMAND = "One Redis command line (e.g. GET key) or one MongoDB shell expression (e.g. db.users.find({}).limit(10))";

    private AiToolDescriptionEnum() {
    }
}
