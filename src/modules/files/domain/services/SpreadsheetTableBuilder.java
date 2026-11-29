package modules.files.domain.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.Primitives;

import modules.files.domain.enums.FilesColumnKindEnum;
import modules.files.domain.enums.FilesConfigEnum;
import modules.files.domain.enums.FilesKeyEnum;
import modules.files.domain.entities.FileTableEntity;

/**
 * Una hoja de calculo como tabla, sin saber de que libreria sale: las celdas llegan ya leidas como Double, String,
 * Boolean, LocalDate, LocalDateTime, LocalTime o null (vacia). La primera fila es la cabecera; las filas vacias del
 * final no cuentan, las de en medio si (son filas con todo NULL, asi cada fila de la tabla es la misma fila de la hoja
 * al guardar).
 * <p>
 * Tipos: un numero sin decimales es entero (Long), con decimales real (Double), tal cual lo guarda la hoja; un booleano,
 * 1/0 en una columna booleana; una fecha, texto ISO (2026-11-28, 2026-11-28 10:30:00, 10:30:00), que SQLite entiende con
 * date() y compara bien como texto. Una columna que mezcla tipos es de texto. Lo mismo decide al guardar si una celda ha
 * cambiado (getSqlValue + isSameValue): las que no, no se tocan y conservan su formato y su formula.
 */
public final class SpreadsheetTableBuilder {

    private static final double MAX_EXACT_LONG = 1e15;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private SpreadsheetTableBuilder() {
    }

    public static SpreadsheetTableBuilder getInstance() {
        return new SpreadsheetTableBuilder();
    }

    /**
     * @param cells las filas de la hoja, cabecera incluida, cada una con sus celdas desde la columna A
     */
    public FileTableEntity getTable(String format, String sheetName, List<List<Object>> cells) {
        int rowsCount = cells.size();
        while (rowsCount > 0 && isBlankRow(cells.get(rowsCount - 1))) rowsCount--;
        int columnsCount = 0;
        for (int rowIndex = 0; rowIndex < rowsCount; rowIndex++) columnsCount = Math.max(columnsCount, getUsedColumnsCount(cells.get(rowIndex)));

        List<String> rawNames = new ArrayList<>();
        for (int columnIndex = 0; columnIndex < columnsCount; columnIndex++) {
            Object headerCell = rowsCount == 0 ? null : getCell(cells.getFirst(), columnIndex);
            rawNames.add(headerCell == null ? "" : getText(getNormalized(headerCell)));
        }
        List<String> columnNames = ColumnNamesBuilder.getInstance().getColumnNames(rawNames);

        List<List<Object>> dataCells = rowsCount < 2 ? List.of() : cells.subList(1, rowsCount);
        List<String> columnKinds = new ArrayList<>();
        for (int columnIndex = 0; columnIndex < columnsCount; columnIndex++) columnKinds.add(getColumnKind(dataCells, columnIndex));
        List<List<Object>> rows = new ArrayList<>();
        for (List<Object> rowCells : dataCells) {
            List<Object> row = new ArrayList<>();
            for (int columnIndex = 0; columnIndex < columnsCount; columnIndex++) row.add(getSqlValue(getCell(rowCells, columnIndex), columnKinds.get(columnIndex)));
            rows.add(row);
        }
        return FileTableEntity.fromPrimitives(Primitives.of(
            FilesKeyEnum.FILE_FORMAT, format,
            FilesKeyEnum.SHEET_NAME, sheetName,
            FilesKeyEnum.CSV_DELIMITER, "",
            FilesKeyEnum.LINE_SEPARATOR, FilesConfigEnum.LINE_SEPARATOR_LF,
            FilesKeyEnum.HAS_BOM, false,
            FilesKeyEnum.COLUMN_NAMES, columnNames,
            FilesKeyEnum.COLUMN_KINDS, columnKinds,
            FilesKeyEnum.EXPLICIT_NULL_COLUMNS, List.of(),
            FilesKeyEnum.ROWS, rows
        ));
    }

    /**
     * Una celda leida, al valor de SQLite de su columna: lo que se carga y con lo que se compara al guardar.
     */
    public Object getSqlValue(Object cell, String kind) {
        if (cell == null) return null;
        Object value = getNormalized(cell);
        boolean isNumberKind = FilesColumnKindEnum.INTEGER.equals(kind) || FilesColumnKindEnum.REAL.equals(kind);
        if (isNumberKind && value instanceof Number) return value;
        if (FilesColumnKindEnum.BOOLEAN.equals(kind) && value instanceof Boolean bool) return bool ? 1L : 0L;
        return getText(value);
    }

    /**
     * El mismo dato: NULL con NULL, numeros por su valor (7 y 7.0 son iguales), el resto por su texto. Un numero y un
     * texto nunca son iguales (7 no es "7": la celda cambia de tipo).
     */
    public boolean isSameValue(Object cellValue, Object tableValue) {
        if (cellValue == null || tableValue == null) return cellValue == tableValue;
        boolean isCellNumber = cellValue instanceof Number;
        if (isCellNumber != tableValue instanceof Number) return false;
        if (isCellNumber) return new BigDecimal(String.valueOf(cellValue)).compareTo(new BigDecimal(String.valueOf(tableValue))) == 0;
        return String.valueOf(cellValue).equals(String.valueOf(tableValue));
    }

    /**
     * Si la celda leida de la hoja ya tiene ese valor de la tabla, en una columna de ese tipo.
     */
    public boolean isSameCell(Object cell, Object tableValue, String kind) {
        return isSameValue(getSqlValue(cell, kind), tableValue);
    }

    /**
     * El valor de SQLite como celda, con el tipo de su columna: null, Boolean, Double, una fecha (LocalDate,
     * LocalDateTime o LocalTime) o String. Un texto ISO en una columna de fechas vuelve a ser fecha; "true"/"false" o
     * 1/0 en una booleana vuelven a ser booleano.
     */
    public Object getCellValue(Object tableValue, String kind) {
        if (tableValue == null) return null;
        if (tableValue instanceof Number number) {
            if (FilesColumnKindEnum.BOOLEAN.equals(kind)) return number.longValue() != 0;
            return number.doubleValue();
        }
        String text = String.valueOf(tableValue);
        Temporal temporal = FilesColumnKindEnum.DATE.equals(kind) ? getTemporal(text) : null;
        if (temporal != null) return temporal;
        if (FilesColumnKindEnum.BOOLEAN.equals(kind) && ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text))) {
            return Boolean.parseBoolean(text);
        }
        return text;
    }

    /**
     * El texto ISO de una columna de fechas como fecha para la hoja (LocalDate, LocalDateTime o LocalTime); null si no
     * lo es (lo que se escribio a mano se guarda como texto, sin perderlo).
     */
    public Temporal getTemporal(String text) {
        String trimmedText = text.trim();
        try {
            if (trimmedText.length() == 10) return LocalDate.parse(trimmedText);
            if (trimmedText.length() == 8) return LocalTime.parse(trimmedText, TIME_FORMATTER);
            return LocalDateTime.parse(trimmedText.replace('T', ' '), DATE_TIME_FORMATTER);
        }
        catch (DateTimeParseException e) {
            // no es una fecha ISO: va como texto
            return null;
        }
    }

    private String getColumnKind(List<List<Object>> dataCells, int columnIndex) {
        String kind = null;
        for (List<Object> rowCells : dataCells) {
            Object cell = getCell(rowCells, columnIndex);
            if (cell == null) continue;
            String valueKind = getValueKind(getNormalized(cell));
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

    private String getValueKind(Object value) {
        if (value instanceof Long) return FilesColumnKindEnum.INTEGER;
        if (value instanceof Number) return FilesColumnKindEnum.REAL;
        if (value instanceof Boolean) return FilesColumnKindEnum.BOOLEAN;
        if (value instanceof Temporal) return FilesColumnKindEnum.DATE;
        return FilesColumnKindEnum.STRING;
    }

    /**
     * Las hojas guardan todo numero como double: sin decimales (y sin perder precision) pasa a Long.
     */
    private Object getNormalized(Object cell) {
        if (!(cell instanceof Double doubleValue)) return cell;
        boolean isExactLong = doubleValue == Math.rint(doubleValue) && Math.abs(doubleValue) < MAX_EXACT_LONG;
        return isExactLong ? (Object) doubleValue.longValue() : doubleValue;
    }

    private String getText(Object value) {
        if (value instanceof LocalDateTime dateTime) return dateTime.format(DATE_TIME_FORMATTER);
        if (value instanceof LocalTime time) return time.format(TIME_FORMATTER);
        return ColumnKindResolver.getInstance().getText(value);
    }

    private Object getCell(List<Object> rowCells, int columnIndex) {
        return columnIndex < rowCells.size() ? rowCells.get(columnIndex) : null;
    }

    private int getUsedColumnsCount(List<Object> rowCells) {
        int usedCount = rowCells.size();
        while (usedCount > 0 && rowCells.get(usedCount - 1) == null) usedCount--;
        return usedCount;
    }

    private boolean isBlankRow(List<Object> rowCells) {
        return getUsedColumnsCount(rowCells) == 0;
    }
}
