package modules.shared.domain.services;

import java.util.ArrayList;
import java.util.List;

/**
 * Trocea un script SQL de confianza (las migraciones de la BD local) en sentencias: el ";" solo corta fuera de
 * comillas ('', "", ``, []) y de comentarios (-- y /* *&#47;). Un trozo que solo tiene espacios o comentarios no es una
 * sentencia. No sabe de DELIMITER, cuerpos $$ ni triggers: para el editor de queries esta SqlStatementSplitter (query).
 */
public final class SqlScriptSplitter {

    private SqlScriptSplitter() {
    }

    public static SqlScriptSplitter getInstance() {
        return new SqlScriptSplitter();
    }

    public List<String> getStatements(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean hasCode = false;
        int length = sql.length();
        int i = 0;
        while (i < length) {
            char character = sql.charAt(i);
            char next = i + 1 < length ? sql.charAt(i + 1) : '\0';
            if (character == '-' && next == '-') {
                int end = sql.indexOf('\n', i);
                end = end < 0 ? length : end;
                current.append(sql, i, end);
                i = end;
                continue;
            }
            if (character == '/' && next == '*') {
                int end = sql.indexOf("*/", i + 2);
                end = end < 0 ? length : end + 2;
                current.append(sql, i, end);
                i = end;
                continue;
            }
            if (character == '\'' || character == '"' || character == '`' || character == '[') {
                int end = getQuotedEnd(sql, i, character == '[' ? ']' : character);
                current.append(sql, i, end);
                hasCode = true;
                i = end;
                continue;
            }
            if (character == ';') {
                addStatement(statements, current, hasCode);
                current.setLength(0);
                hasCode = false;
                i++;
                continue;
            }
            if (!Character.isWhitespace(character)) hasCode = true;
            current.append(character);
            i++;
        }
        addStatement(statements, current, hasCode);
        return statements;
    }

    /**
     * La posicion tras la comilla que cierra; una comilla doblada ('') es una comilla dentro del literal.
     */
    private int getQuotedEnd(String sql, int start, char closing) {
        int i = start + 1;
        while (i < sql.length()) {
            if (sql.charAt(i) != closing) {
                i++;
                continue;
            }
            if (i + 1 < sql.length() && sql.charAt(i + 1) == closing) {
                i += 2;
                continue;
            }
            return i + 1;
        }
        return sql.length();
    }

    private void addStatement(List<String> statements, StringBuilder current, boolean hasCode) {
        if (hasCode) statements.add(current.toString().trim());
    }
}
