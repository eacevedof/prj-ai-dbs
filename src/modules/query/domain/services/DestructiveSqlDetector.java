package modules.query.domain.services;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import modules.query.domain.entities.SqlStatementEntity;

/**
 * Las sentencias que en una conexion de produccion piden confirmacion (feature 44): UPDATE o DELETE sin WHERE, DROP y
 * TRUNCATE, y ALTER TABLE ... DROP (columna, restriccion...). Se miran sin comentarios ni literales, asi un 'where' dentro de una cadena o un `where` entre comillas
 * invertidas no cuenta como WHERE.
 */
public final class DestructiveSqlDetector {

    // un solo patron, de izquierda a derecha: lo que empieza antes gana ('--' dentro de una cadena no es comentario)
    private static final Pattern COMMENTS_AND_LITERALS_PATTERN = Pattern.compile(
        "'(?:[^'\\\\]|\\\\.|'')*'|\"(?:[^\"\\\\]|\\\\.|\"\")*\"|`[^`]*`|--[ \\t][^\\n]*|--$|#[^\\n]*|/\\*(?s:.*?)\\*/",
        Pattern.MULTILINE
    );
    private static final Pattern WITH_PREFIX_PATTERN = Pattern.compile("^WITH\\b");
    private static final Pattern DROP_PATTERN = Pattern.compile("\\bDROP\\b");
    private static final Set<String> DML_WORDS = Set.of("SELECT", "INSERT", "UPDATE", "DELETE", "MERGE", "REPLACE");

    private DestructiveSqlDetector() {
    }

    public static DestructiveSqlDetector getInstance() {
        return new DestructiveSqlDetector();
    }

    public List<SqlStatementEntity> getDestructiveStatements(List<SqlStatementEntity> statements) {
        List<SqlStatementEntity> destructiveStatements = new ArrayList<>();
        for (SqlStatementEntity statement : statements) {
            if (isDestructive(statement.getSql())) {
                destructiveStatements.add(statement);
            }
        }
        return destructiveStatements;
    }

    /**
     * Sin conocer el motor, '#' se trata siempre como comentario de linea (en MySQL lo es; en PostgreSQL y SQL Server no).
     * Es el lado seguro: lo que queda tras un '#' se ignora, asi que un WHERE escondido ahi no libra a un UPDATE/DELETE de
     * pedir confirmacion.
     */
    public boolean isDestructive(String sql) {
        String normalizedSql = getNormalizedSql(sql);
        int statementStart = getStatementStart(normalizedSql);
        String statementSql = normalizedSql.substring(statementStart);
        String firstWord = statementSql.split("\\s+", 2)[0];
        return switch (firstWord) {
            case "DROP", "TRUNCATE" -> true;
            case "ALTER" -> DROP_PATTERN.matcher(statementSql).find();
            case "UPDATE", "DELETE" -> findTopLevelWord(statementSql, Set.of("WHERE")) < 0;
            default -> false;
        };
    }

    /**
     * Donde empieza la sentencia de verdad: tras un prefijo {@code WITH [RECURSIVE] x AS (...)[, y AS (...)]} es la primera
     * palabra DML fuera de parentesis (WITH ... DELETE / UPDATE ...). Sin WITH, el principio.
     */
    private int getStatementStart(String normalizedSql) {
        if (!WITH_PREFIX_PATTERN.matcher(normalizedSql).find()) return 0;
        int dmlStart = findTopLevelWord(normalizedSql, DML_WORDS);
        return Math.max(dmlStart, 0);
    }

    /**
     * Posicion de la primera de esas palabras fuera de parentesis, o -1. Asi el WHERE de una subconsulta
     * (UPDATE t SET a = (SELECT ... WHERE ...)) no cuenta como el de la sentencia.
     */
    private int findTopLevelWord(String normalizedSql, Set<String> words) {
        int depth = 0;
        int index = 0;
        while (index < normalizedSql.length()) {
            char current = normalizedSql.charAt(index);
            if (current == '(') depth++;
            if (current == ')') depth--;
            if (depth != 0 || !Character.isLetter(current)) {
                index++;
                continue;
            }
            int wordEnd = index;
            while (wordEnd < normalizedSql.length() && isWordChar(normalizedSql.charAt(wordEnd))) wordEnd++;
            if (words.contains(normalizedSql.substring(index, wordEnd))) return index;
            index = wordEnd;
        }
        return -1;
    }

    private boolean isWordChar(char character) {
        return Character.isLetterOrDigit(character) || character == '_' || character == '$';
    }

    /**
     * El SQL en mayusculas sin comentarios, con cada literal como " x " y cada comentario como " ". Lo usa tambien
     * {@code ReadOnlySqlGuard} de aichat para mirar palabras clave sin que cuenten las cadenas ni los comentarios.
     */
    public String getNormalizedSql(String sql) {
        // un literal queda como "x" (sigue habiendo algo); un comentario desaparece (no puede ser la primera palabra)
        String normalizedSql = COMMENTS_AND_LITERALS_PATTERN.matcher(sql).replaceAll(matchResult -> {
            char first = matchResult.group().charAt(0);
            return first == '\'' || first == '"' || first == '`' ? " x " : " ";
        });
        return normalizedSql.trim().toUpperCase(Locale.ROOT);
    }
}
