package modules.files.infrastructure.components;

/**
 * Lo que ExcelWorkbookConverter y OdsWorkbookConverter escriben en la hoja de una tabla, sin saber de tablas ni de
 * tipos de columna: celdas por fila y columna (la fila 0 es la cabecera). Quien escribe (el repositorio) decide que va
 * en cada celda y si la que ya hay en la hoja tiene ese dato, para no tocarla (conserva formato y formula).
 */
public interface SpreadsheetSheetContent {

    String getSheetName();

    /**
     * Con la cabecera.
     */
    int getRowsCount();

    int getColumnsCount();

    /**
     * Lo que va en la celda: null (vacia), Boolean, Double, LocalDate, LocalDateTime, LocalTime o String.
     */
    Object getCellValue(int rowIndex, int columnIndex);

    /**
     * Si la celda leida de la hoja (Double, String, Boolean, fecha o null) ya tiene el dato de esa posicion.
     */
    boolean isSameCell(int rowIndex, int columnIndex, Object cell);
}
