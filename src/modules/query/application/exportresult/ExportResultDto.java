package modules.query.application.exportresult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

/**
 * "Exportar como..." de la rejilla (feature 9): lo que elige el dialogo. rows son las filas a exportar (todas o solo
 * las marcadas) con todas sus columnas; columnIndexes, las columnas elegidas, en el orden de la rejilla. options lleva
 * las opciones de ResultExportOptionsEntity tal como se escribieron: los separadores de CSV NO se recortan (un
 * espacio o un tabulador son un separador valido).
 */
public final class ExportResultDto {

    private final String filePath;
    private final String format;
    private final String charsetLabel;
    private final List<String> columnNames;
    private final List<List<String>> rows;
    private final List<Integer> columnIndexes;
    private final Map<String, Object> options;
    private final String createTableSql;

    @SuppressWarnings("unchecked")
    private ExportResultDto(Map<String, Object> primitives) {
        this.filePath = getTrimmedString(primitives.get("filePath"));
        this.format = getTrimmedString(primitives.get("format"));
        this.charsetLabel = getTrimmedString(primitives.get("charsetLabel"));
        Object columnNamesValue = primitives.get("columnNames");
        this.columnNames = columnNamesValue instanceof List<?> list ? List.copyOf((List<String>) list) : List.of();
        Object rowsValue = primitives.get("rows");
        // las celdas pueden ser null (NULL de la BD): List.copyOf no las admite
        this.rows = rowsValue instanceof List<?> list ? new ArrayList<>((List<List<String>>) list) : List.of();
        List<Integer> indexes = new ArrayList<>();
        if (primitives.get("columnIndexes") instanceof List<?> list) {
            for (Object columnIndex : list) indexes.add(getInt(columnIndex));
        }
        this.columnIndexes = List.copyOf(indexes);
        Object optionsValue = primitives.get("options");
        this.options = optionsValue instanceof Map<?, ?> map ? new HashMap<>((Map<String, Object>) map) : Map.of();
        this.createTableSql = getTrimmedString(primitives.get("createTableSql"));
    }

    public static ExportResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ExportResultDto(primitives);
    }

    public String getFilePath() {
        return filePath;
    }

    /**
     * Uno de ResultExportFormatEnum.VALUES.
     */
    public String getFormat() {
        return format;
    }

    /**
     * Una de ResultExportCharsetEnum.CHARSET_LABELS ("" o desconocida = UTF-8).
     */
    public String getCharsetLabel() {
        return charsetLabel;
    }

    public List<String> getColumnNames() {
        return columnNames;
    }

    public List<List<String>> getRows() {
        return rows;
    }

    public List<Integer> getColumnIndexes() {
        return columnIndexes;
    }

    /**
     * Las claves de ResultExportOptionsEntity menos charset y createTableSql, que pone el servicio.
     */
    public Map<String, Object> getOptions() {
        return options;
    }

    /**
     * El CREATE TABLE que va delante de los INSERT (solo SQL; "" = sin el).
     */
    public String getCreateTableSql() {
        return createTableSql;
    }
}
