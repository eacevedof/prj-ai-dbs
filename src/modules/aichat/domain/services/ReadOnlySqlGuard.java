package modules.aichat.domain.services;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;

import modules.query.domain.entities.SqlStatementEntity;
import modules.query.domain.services.DestructiveSqlDetector;
import modules.query.domain.services.SqlStatementSplitter;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Clasifica el SQL que pide la IA: una sola sentencia y, de ella, si es <b>seguro</b> que solo lee. Es dominio puro: no
 * toca la BD. Lo que no es lectura segura no se rechaza: va al permiso de escritura (RunAiToolService), que en una
 * conexion sin el check "Escritura IA" le pregunta al usuario. Por eso, ante la duda, aqui se dice "no es lectura": un
 * falso positivo (una columna llamada "update") solo cuesta una pregunta.
 * <p>
 * Reglas de lectura, en orden: nada que el normalizador no sepa leer igual que el motor (barra invertida, comentario
 * ejecutable de MySQL/MariaDB, cadena con dolares de PostgreSQL); la primera palabra en la lista de lectura; ninguna
 * palabra de escritura o de efecto en otra parte; PRAGMA sin "=" y, con parentesis, solo los de consulta. Los literales,
 * identificadores entre comillas y comentarios se quitan antes de mirar las palabras, con las reglas de cada motor.
 */
public final class ReadOnlySqlGuard {

    private static final String PRAGMA = "PRAGMA";
    private static final String ASSIGNMENT = "=";
    private static final String OPEN_PARENTHESIS = "(";
    private static final String SCHEMA_SEPARATOR = ".";
    private static final List<String> ALLOWED_FIRST_WORDS = List.of(
        "SELECT", "SHOW", "DESCRIBE", "DESC", "EXPLAIN", "WITH", PRAGMA, "VALUES"
    );
    // PRAGMA de SQLite que llevan argumento entre parentesis y solo consultan
    private static final List<String> READ_PRAGMAS_WITH_ARGUMENT = List.of(
        "TABLE_INFO", "TABLE_XINFO", "TABLE_LIST", "INDEX_LIST", "INDEX_INFO", "INDEX_XINFO", "FOREIGN_KEY_LIST",
        "FOREIGN_KEY_CHECK", "INTEGRITY_CHECK", "QUICK_CHECK"
    );
    // palabras completas (\b) y frases con espacios; las funciones van enteras porque \b toma el "_" por letra; las que
    // acaban en \w+ cubren una familia (pg_try_advisory_lock, pg_advisory_xact_lock_shared...)
    private static final List<String> FORBIDDEN_WORDS = List.of(
        "INSERT", "UPDATE", "DELETE", "MERGE", "UPSERT", "REPLACE\\s+INTO", "CREATE", "ALTER", "DROP", "TRUNCATE",
        "RENAME", "GRANT", "REVOKE", "CALL", "EXEC", "EXECUTE", "DO", "HANDLER", "LOAD", "LOCK", "UNLOCK", "SET", "USE",
        "ATTACH", "DETACH", "VACUUM", "REINDEX", "ANALYZE", "OPTIMIZE", "COPY", "INTO", "FOR UPDATE", "FOR SHARE",
        "FOR NO KEY UPDATE", "FOR KEY SHARE", "NOTIFY", "LISTEN",
        "SLEEP", "BENCHMARK", "PG_SLEEP\\w*", "WAITFOR", "NEXT VALUE FOR",
        "LOAD_FILE", "NEXTVAL", "SETVAL", "SET_CONFIG", "PG_READ_FILE", "PG_READ_BINARY_FILE", "PG_LS_DIR",
        "PG_STAT_FILE", "PG_FILE_\\w+", "PG_TERMINATE_BACKEND", "PG_CANCEL_BACKEND", "PG_RELOAD_CONF",
        "PG_ROTATE_LOGFILE", "PG_NOTIFY", "PG_(?:TRY_)?ADVISORY_\\w+", "LO_IMPORT", "LO_EXPORT", "LO_UNLINK",
        "LO_CREATE", "LO_PUT", "DBLINK\\w*", "GET_LOCK", "RELEASE_LOCK", "RELEASE_ALL_LOCKS",
        "(?:QUERY|TABLE|CURSOR)_TO_XML\\w*", "PG_STAT_RESET\\w*", "PG_SWITCH_WAL",
        "OPENROWSET", "OPENQUERY", "OPENDATASOURCE", "XP_\\w+", "SP_\\w+", "LOAD_EXTENSION",
        "BACKUP", "RESTORE", "SHUTDOWN", "KILL", "DBCC", "RECONFIGURE", "DENY", "WRITETEXT", "UPDATETEXT", "CHECKPOINT"
    );
    private static final List<Pattern> FORBIDDEN_PATTERNS = FORBIDDEN_WORDS.stream()
        .map(word -> Pattern.compile(
            AiChatConfigEnum.REGEX_WORD_BOUNDARY + word.replace(" ", AiChatConfigEnum.REGEX_WHITESPACE) + AiChatConfigEnum.REGEX_WORD_BOUNDARY
        ))
        .toList();
    // lo que el motor ejecuta aunque parezca comentario o cadena: /*! y /*M! de MySQL/MariaDB, $tag$ de PostgreSQL
    private static final Pattern EXECUTABLE_COMMENT_PATTERN = Pattern.compile("/\\*M?!", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOLLAR_QUOTE_PATTERN = Pattern.compile("\\$\\w*\\$");
    // literales, identificadores y comentarios de cada motor, sin escapes con barra (la barra ya no es lectura segura)
    private static final Pattern PGSQL_TOKENS_PATTERN = Pattern.compile(
        "'(?:[^']|'')*'|\"(?:[^\"]|\"\")*\"|--[^\\n]*|/\\*(?s:.*?)\\*/"
    );
    private static final Pattern MSSQL_TOKENS_PATTERN = Pattern.compile(
        "'(?:[^']|'')*'|\"(?:[^\"]|\"\")*\"|\\[[^\\]]*\\]|--[^\\n]*|/\\*(?s:.*?)\\*/"
    );
    private static final Pattern SQLITE_TOKENS_PATTERN = Pattern.compile(
        "'(?:[^']|'')*'|\"(?:[^\"]|\"\")*\"|`(?:[^`]|``)*`|\\[[^\\]]*\\]|--[^\\n]*|/\\*(?s:.*?)\\*/"
    );
    private static final String LITERAL_PLACEHOLDER = " x ";
    private static final String COMMENT_PLACEHOLDER = " ";

    private final String dbEngine;

    private ReadOnlySqlGuard(String dbEngine) {
        this.dbEngine = dbEngine;
    }

    public static ReadOnlySqlGuard getInstance(String dbEngine) {
        return new ReadOnlySqlGuard(dbEngine);
    }

    /**
     * Una herramienta lanza una sola sentencia: asi lo que el usuario confirma es exactamente lo que se ejecuta.
     * @throws AiChatException (400) si no hay sentencia o hay mas de una
     */
    public void failIfNotOneStatement(String sql) {
        List<SqlStatementEntity> statements = SqlStatementSplitter.getInstance(dbEngine).getStatements(sql);
        if (statements.isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.EMPTY_SQL));
        }
        if (statements.size() > 1) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.ONLY_ONE_STATEMENT));
        }
    }

    /**
     * true solo si es seguro que la sentencia no escribe ni tiene efectos; ante la duda, false (escritura).
     */
    public boolean isReadOnly(String sql) {
        if (sql.contains(AiChatConfigEnum.ESCAPE_CHAR) && !DbEngineEnum.MSSQL.equals(dbEngine) && !DbEngineEnum.SQLITE.equals(dbEngine)) {
            return false;
        }
        if (EXECUTABLE_COMMENT_PATTERN.matcher(sql).find() || DOLLAR_QUOTE_PATTERN.matcher(sql).find()) {
            return false;
        }

        String normalizedSql = getNormalizedSql(sql);
        String firstWord = normalizedSql.split(AiChatConfigEnum.REGEX_WHITESPACE, 2)[0];
        if (!ALLOWED_FIRST_WORDS.contains(firstWord)) return false;
        if (PRAGMA.equals(firstWord) && !isReadPragma(normalizedSql)) return false;
        for (Pattern forbiddenPattern : FORBIDDEN_PATTERNS) {
            if (forbiddenPattern.matcher(normalizedSql).find()) return false;
        }
        return true;
    }

    /**
     * PRAGMA x lee; PRAGMA x = y y PRAGMA x(y) escriben, salvo los PRAGMA de consulta (table_info(t)...).
     */
    private boolean isReadPragma(String normalizedSql) {
        if (normalizedSql.contains(ASSIGNMENT)) return false;
        if (!normalizedSql.contains(OPEN_PARENTHESIS)) return true;

        String pragmaName = normalizedSql.substring(PRAGMA.length()).trim().split(AiChatConfigEnum.REGEX_PRAGMA_NAME_END, 2)[0];
        int schemaSeparator = pragmaName.lastIndexOf(SCHEMA_SEPARATOR);
        if (schemaSeparator >= 0) pragmaName = pragmaName.substring(schemaSeparator + 1);
        return READ_PRAGMAS_WITH_ARGUMENT.contains(pragmaName);
    }

    /**
     * Un identificador entre comillas (no un literal ni un comentario) seguido de "(" es una llamada a funcion.
     */
    private boolean isQuotedFunctionName(String token, String sql, int tokenEnd) {
        if (token.startsWith(AiChatConfigEnum.SQL_QUOTE)) return false;
        int next = tokenEnd;
        while (next < sql.length() && Character.isWhitespace(sql.charAt(next))) next++;
        return next < sql.length() && sql.startsWith(OPEN_PARENTHESIS, next);
    }

    /**
     * El SQL en mayusculas, cada literal o identificador entre comillas como " x " (salvo el nombre de una funcion, que
     * queda sin comillas) y cada comentario como " ", con las
     * reglas de comillas y comentarios del motor (MySQL: las del editor, DestructiveSqlDetector).
     */
    private String getNormalizedSql(String sql) {
        Pattern tokensPattern = switch (dbEngine) {
            case DbEngineEnum.PGSQL -> PGSQL_TOKENS_PATTERN;
            case DbEngineEnum.MSSQL -> MSSQL_TOKENS_PATTERN;
            case DbEngineEnum.SQLITE -> SQLITE_TOKENS_PATTERN;
            default -> null;
        };
        if (tokensPattern == null) {
            return DestructiveSqlDetector.getInstance().getNormalizedSql(sql);
        }
        String normalizedSql = tokensPattern.matcher(sql).replaceAll(matchResult -> {
            String token = matchResult.group();
            if (token.startsWith(AiChatConfigEnum.SQL_LINE_COMMENT) || token.startsWith(AiChatConfigEnum.SQL_BLOCK_COMMENT)) return COMMENT_PLACEHOLDER;
            if (!isQuotedFunctionName(token, sql, matchResult.end())) return LITERAL_PLACEHOLDER;
            // "set_config"(...) llama a la funcion igual que set_config(...): se compara sin comillas
            return Matcher.quoteReplacement(token.substring(1, token.length() - 1));
        });
        return normalizedSql.trim().toUpperCase(Locale.ROOT);
    }
}
