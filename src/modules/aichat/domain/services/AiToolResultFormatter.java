package modules.aichat.domain.services;

import java.util.List;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * Convierte un resultado tabular en texto compacto para el modelo: cabecera y filas separadas por tabuladores, NULL para
 * las celdas nulas, celdas largas cortadas, y la linea final con el tope de filas. Si el texto pasa de
 * {@link AiChatConfigEnum#MAX_TOOL_RESULT_CHARS} se corta. El texto es para el modelo: va en ingles, sin .po.
 */
public final class AiToolResultFormatter {

    private static final String NULL_TEXT = "NULL";
    private static final String CELL_CUT = "…";
    private static final String TRUNCATED_NOTICE = "\n… truncated, refine the query";
    private static final String CELL_SEPARATOR = "\t";
    private static final String LINE_SEPARATOR = "\n";
    private static final String CARRIAGE_RETURN = "\r";
    private static final String ESCAPED_CELL_SEPARATOR = "\\t";
    private static final String ESCAPED_LINE_SEPARATOR = "\\n";
    private static final String ESCAPED_CARRIAGE_RETURN = "\\r";
    private static final String ROWS_LABEL = "\nrows: ";
    private static final String CAPPED_AT_LABEL = " (capped at ";
    private static final String CAPPED_AT_END = ")";

    private AiToolResultFormatter() {
    }

    public static AiToolResultFormatter getInstance() {
        return new AiToolResultFormatter();
    }

    /**
     * @param columnNames los nombres de columna (cabecera)
     * @param rows        las filas, con null para NULL
     */
    public String getTableAsText(List<String> columnNames, List<List<String>> rows) {
        return getTruncatedText(getTableWithRowCount(columnNames, rows).toString());
    }

    /**
     * La tabla de una consulta que llego al tope de filas (hay mas en la BD): lo dice en la linea final.
     * @param maxRows el tope de filas que se aplico
     */
    public String getCappedTableAsText(List<String> columnNames, List<List<String>> rows, int maxRows) {
        StringBuilder tableWithRowCount = getTableWithRowCount(columnNames, rows);
        tableWithRowCount.append(CAPPED_AT_LABEL).append(maxRows).append(CAPPED_AT_END);
        return getTruncatedText(tableWithRowCount.toString());
    }

    private StringBuilder getTableWithRowCount(List<String> columnNames, List<List<String>> rows) {
        StringBuilder tableWithRowCount = new StringBuilder();
        tableWithRowCount.append(String.join(CELL_SEPARATOR, columnNames.stream().map(this::getCellText).toList()));
        for (List<String> row : rows) {
            tableWithRowCount.append(LINE_SEPARATOR).append(String.join(CELL_SEPARATOR, row.stream().map(this::getCellText).toList()));
        }
        return tableWithRowCount.append(ROWS_LABEL).append(rows.size());
    }

    private String getCellText(String value) {
        if (value == null) {
            return NULL_TEXT;
        }
        String oneLine = value.replace(CARRIAGE_RETURN, ESCAPED_CARRIAGE_RETURN)
            .replace(LINE_SEPARATOR, ESCAPED_LINE_SEPARATOR)
            .replace(CELL_SEPARATOR, ESCAPED_CELL_SEPARATOR);
        if (oneLine.length() <= AiChatConfigEnum.MAX_CELL_CHARS) {
            return oneLine;
        }
        return oneLine.substring(0, AiChatConfigEnum.MAX_CELL_CHARS) + CELL_CUT;
    }

    private String getTruncatedText(String text) {
        if (text.length() <= AiChatConfigEnum.MAX_TOOL_RESULT_CHARS) {
            return text;
        }
        return text.substring(0, AiChatConfigEnum.MAX_TOOL_RESULT_CHARS) + TRUNCATED_NOTICE;
    }
}
