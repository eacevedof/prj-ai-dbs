package modules.files.domain.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import modules.shared.domain.Primitives;

import modules.files.domain.enums.FilesColumnKindEnum;
import modules.files.domain.enums.FilesFormatEnum;
import modules.files.domain.enums.FilesKeyEnum;
import modules.files.domain.entities.FileTableEntity;

/**
 * Un fichero JSON (lista de objetos) como tabla, sin saber de que libreria sale: cada objeto llega ya leido como un
 * Map ordenado de clave a Long, Double, Boolean, String o null (un null presente es un null explicito; una clave que
 * falta no esta en el Map), y los objetos y listas anidados como su texto JSON, con su clave en nestedJsonKeys. Las
 * columnas son todas las claves, en el orden en que aparecen.
 * <p>
 * Tipos de columna: entera si todos los valores lo son, real si son numeros, booleana, JSON si son anidados; si se
 * mezclan tipos, texto. Los null y las claves que faltan no cuentan. Al guardar, lo mismo al reves: cada celda al tipo
 * de su columna y, si no encaja (texto en una columna entera), como texto.
 */
public final class JsonTableBuilder {

    private static final Pattern LONG_PATTERN = Pattern.compile("-?(0|[1-9]\\d{0,17})");
    private static final Pattern DOUBLE_PATTERN = Pattern.compile("-?\\d+(\\.\\d+)?([eE][-+]?\\d+)?");

    private JsonTableBuilder() {
    }

    public static JsonTableBuilder getInstance() {
        return new JsonTableBuilder();
    }

    /**
     * @param nestedJsonKeys por cada objeto, las claves cuyo valor es un objeto o una lista anidados (en texto JSON)
     */
    public FileTableEntity getTable(
        boolean isArray, List<Map<String, Object>> documents, List<Set<String>> nestedJsonKeys, String lineSeparator, boolean hasBom
    ) {
        Map<String, List<String>> kindsByKey = new LinkedHashMap<>();
        for (Map<String, Object> document : documents) {
            for (String key : document.keySet()) kindsByKey.computeIfAbsent(key, newKey -> new ArrayList<>());
        }
        for (int documentIndex = 0; documentIndex < documents.size(); documentIndex++) {
            Map<String, Object> document = documents.get(documentIndex);
            Set<String> documentNestedKeys = nestedJsonKeys.get(documentIndex);
            for (Map.Entry<String, List<String>> keyKinds : kindsByKey.entrySet()) {
                Object value = document.get(keyKinds.getKey());
                if (value == null) continue;
                keyKinds.getValue().add(getValueKind(value, documentNestedKeys.contains(keyKinds.getKey())));
            }
        }
        List<String> keys = new ArrayList<>(kindsByKey.keySet());
        List<String> columnKinds = new ArrayList<>();
        for (List<String> valueKinds : kindsByKey.values()) columnKinds.add(getKind(valueKinds));

        List<String> columnNames = ColumnNamesBuilder.getInstance().getColumnNames(keys);
        List<String> explicitNullColumns = new ArrayList<>();
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> document : documents) {
            List<Object> row = new ArrayList<>();
            for (int columnIndex = 0; columnIndex < keys.size(); columnIndex++) {
                String key = keys.get(columnIndex);
                Object value = document.get(key);
                boolean isExplicitNull = value == null && document.containsKey(key);
                if (isExplicitNull && !explicitNullColumns.contains(columnNames.get(columnIndex))) explicitNullColumns.add(columnNames.get(columnIndex));
                row.add(getSqlValue(value, columnKinds.get(columnIndex)));
            }
            rows.add(row);
        }
        return FileTableEntity.fromPrimitives(Primitives.of(
            FilesKeyEnum.FILE_FORMAT, isArray ? FilesFormatEnum.JSON_ARRAY : FilesFormatEnum.JSON_LINES,
            FilesKeyEnum.CSV_DELIMITER, "",
            FilesKeyEnum.LINE_SEPARATOR, lineSeparator,
            FilesKeyEnum.HAS_BOM, hasBom,
            FilesKeyEnum.COLUMN_NAMES, columnNames,
            FilesKeyEnum.COLUMN_KINDS, columnKinds,
            FilesKeyEnum.EXPLICIT_NULL_COLUMNS, explicitNullColumns,
            FilesKeyEnum.ROWS, rows
        ));
    }

    /**
     * La tabla de vuelta como objetos: cada celda al tipo de su columna (Long, Double, Boolean o String; null si es un
     * null explicito). Una celda NULL de una columna sin null explicitos no se escribe (la clave falta, como estaba).
     */
    public List<Map<String, Object>> getDocuments(FileTableEntity fileTableEntity) {
        List<String> columnNames = fileTableEntity.getColumnNames();
        List<String> columnKinds = fileTableEntity.getColumnKinds();
        List<Map<String, Object>> documents = new ArrayList<>();
        for (List<Object> row : fileTableEntity.getRows()) {
            Map<String, Object> document = new LinkedHashMap<>();
            for (int columnIndex = 0; columnIndex < columnNames.size(); columnIndex++) {
                String columnName = columnNames.get(columnIndex);
                Object value = columnIndex < row.size() ? row.get(columnIndex) : null;
                if (value == null && !fileTableEntity.getExplicitNullColumns().contains(columnName)) continue;
                document.put(columnName, getJsonValue(value, columnKinds.get(columnIndex)));
            }
            documents.add(document);
        }
        return documents;
    }

    /**
     * Las columnas JSON: su texto vuelve a ser un objeto o una lista anidados si es JSON valido (si no, texto).
     */
    public Set<String> getJsonColumns(FileTableEntity fileTableEntity) {
        Set<String> jsonColumns = new LinkedHashSet<>();
        for (int columnIndex = 0; columnIndex < fileTableEntity.getColumnNames().size(); columnIndex++) {
            if (FilesColumnKindEnum.JSON.equals(fileTableEntity.getColumnKinds().get(columnIndex))) jsonColumns.add(fileTableEntity.getColumnNames().get(columnIndex));
        }
        return jsonColumns;
    }

    private String getKind(List<String> valueKinds) {
        String kind = null;
        for (String valueKind : valueKinds) {
            if (kind == null) {
                kind = valueKind;
                continue;
            }
            if (kind.equals(valueKind)) continue;
            boolean isNumberMix = List.of(FilesColumnKindEnum.INTEGER, FilesColumnKindEnum.REAL).containsAll(List.of(kind, valueKind));
            kind = isNumberMix ? FilesColumnKindEnum.REAL : FilesColumnKindEnum.STRING;
        }
        return kind == null ? FilesColumnKindEnum.STRING : kind;
    }

    private String getValueKind(Object value, boolean isNestedJson) {
        if (isNestedJson) return FilesColumnKindEnum.JSON;
        if (value instanceof Long) return FilesColumnKindEnum.INTEGER;
        if (value instanceof Double) return FilesColumnKindEnum.REAL;
        if (value instanceof Boolean) return FilesColumnKindEnum.BOOLEAN;
        return FilesColumnKindEnum.STRING;
    }

    private Object getSqlValue(Object value, String kind) {
        if (value == null) return null;
        if (value instanceof Boolean bool) return FilesColumnKindEnum.BOOLEAN.equals(kind) ? (Object) (bool ? 1L : 0L) : String.valueOf(bool);
        return value;
    }

    /**
     * Lo que haya en la celda, al tipo de su columna; si no encaja (texto en una columna entera), como texto. Una
     * columna JSON da su texto, que el escritor intenta leer como JSON.
     */
    private Object getJsonValue(Object value, String kind) {
        if (value == null) return null;
        String text = String.valueOf(value);
        return switch (kind) {
            case FilesColumnKindEnum.INTEGER -> value instanceof Number number && !(value instanceof Double) ? (Object) number.longValue() : getNumberOrString(text);
            case FilesColumnKindEnum.REAL -> value instanceof Double ? value : getNumberOrString(text);
            case FilesColumnKindEnum.BOOLEAN -> getBooleanOrString(value, text);
            case FilesColumnKindEnum.JSON -> text;
            default -> value instanceof Number ? getNumberOrString(text) : text;
        };
    }

    private Object getNumberOrString(String text) {
        if (LONG_PATTERN.matcher(text).matches()) return Long.parseLong(text);
        if (DOUBLE_PATTERN.matcher(text).matches()) return Double.parseDouble(text);
        return text;
    }

    private Object getBooleanOrString(Object value, String text) {
        if (value instanceof Number number) return number.longValue() != 0;
        if ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text)) return Boolean.parseBoolean(text);
        return text;
    }
}
