package modules.files.infrastructure.components;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.time.LocalTime;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.miachm.sods.Range;
import com.github.miachm.sods.Sheet;
import com.github.miachm.sods.SodsException;
import com.github.miachm.sods.SpreadSheet;

/**
 * OpenDocument (.ods de LibreOffice/OpenOffice) &lt;-&gt; celdas, con SODS. Al leer, cada celda como Double, String,
 * Boolean, LocalDate, LocalDateTime, LocalTime (SODS da las horas como Duration) o null; una formula, por su ultimo
 * resultado guardado. Al escribir, como en Excel, solo la hoja de la tabla y solo las celdas que han cambiado. SODS
 * vuelve a escribir el libro entero con lo que entiende de el: datos, formulas, hojas, estilos de celda y tamanos se
 * conservan; lo que no modela (graficos complejos, macros de otro tipo) puede perderse.
 */
public final class OdsWorkbookConverter {

    private OdsWorkbookConverter() {
    }

    public static OdsWorkbookConverter getInstance() {
        return new OdsWorkbookConverter();
    }

    /**
     * Cada hoja por su nombre, en el orden del libro, con sus filas de celdas desde la A1.
     * @throws IOException si no se puede leer o no es un .ods (SpreadsheetReadException)
     */
    public Map<String, List<List<Object>>> getSheetsCells(InputStream inputStream) throws IOException {
        Map<String, List<List<Object>>> sheetsCells = new LinkedHashMap<>();
        for (Sheet sheet : getSpreadSheet(inputStream).getSheets()) {
            List<List<Object>> rowsCells = new ArrayList<>();
            if (sheet.getMaxRows() > 0 && sheet.getMaxColumns() > 0) {
                for (Object[] rowValues : sheet.getDataRange().getValues()) {
                    List<Object> cells = new ArrayList<>();
                    for (Object value : rowValues) cells.add(getCellValue(value));
                    rowsCells.add(cells);
                }
            }
            sheetsCells.put(sheet.getName(), rowsCells);
        }
        return sheetsCells;
    }

    /**
     * El libro de source con la hoja de la tabla al dia, escrito en target. Si la hoja ya no esta, se crea al final.
     * @throws IOException si no se puede leer o escribir
     */
    public void writeSheet(InputStream source, OutputStream target, SpreadsheetSheetContent sheetContent) throws IOException {
        SpreadSheet spreadSheet = getSpreadSheet(source);
        Sheet sheet = spreadSheet.getSheet(sheetContent.getSheetName());
        if (sheet == null) {
            sheet = new Sheet(sheetContent.getSheetName(), 1, 1);
            spreadSheet.appendSheet(sheet);
        }
        int tableColumnsCount = sheetContent.getColumnsCount();
        int oldRowsCount = sheet.getMaxRows() > 0 && sheet.getMaxColumns() > 0 ? sheet.getDataRange().getNumRows() : 0;
        int oldColumnsCount = sheet.getMaxRows() > 0 && sheet.getMaxColumns() > 0 ? sheet.getDataRange().getNumColumns() : 0;
        int rowsCount = sheetContent.getRowsCount();
        int columnsCount = Math.max(1, tableColumnsCount);
        if (sheet.getMaxRows() < rowsCount) sheet.appendRows(rowsCount - sheet.getMaxRows());
        if (sheet.getMaxColumns() < columnsCount) sheet.appendColumns(columnsCount - sheet.getMaxColumns());

        for (int rowIndex = 0; rowIndex < rowsCount; rowIndex++) writeRow(sheet, rowIndex, sheetContent);
        // lo que tenia datos y ya no es de la tabla (filas borradas, columnas quitadas con SQL) se vacia
        if (oldRowsCount > rowsCount) sheet.getRange(rowsCount, 0, oldRowsCount - rowsCount, Math.max(1, oldColumnsCount)).clear();
        if (oldColumnsCount > tableColumnsCount) {
            sheet.getRange(0, tableColumnsCount, Math.min(rowsCount, sheet.getMaxRows()), oldColumnsCount - tableColumnsCount).clear();
        }
        spreadSheet.save(target);
    }

    /**
     * Las excepciones no comprobadas de SODS para un fichero que no es un .ods valido pasan a ser un fichero ilegible.
     */
    private SpreadSheet getSpreadSheet(InputStream inputStream) throws IOException {
        try {
            return new SpreadSheet(inputStream);
        }
        catch (SodsException e) {
            throw new SpreadsheetReadException(e.getMessage(), e);
        }
    }

    /**
     * Un texto vacio es null; una hora (Duration de menos de un dia), LocalTime; lo que no es un tipo conocido, su texto.
     */
    private Object getCellValue(Object value) {
        if (value == null) return null;
        if (value instanceof String text) return text.isEmpty() ? null : text;
        if (value instanceof Double || value instanceof Boolean || value instanceof Temporal) return value;
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof Duration duration && !duration.isNegative() && duration.toDays() == 0) return LocalTime.ofSecondOfDay(duration.toSeconds());
        return String.valueOf(value);
    }

    private void writeRow(Sheet sheet, int rowIndex, SpreadsheetSheetContent sheetContent) {
        for (int columnIndex = 0; columnIndex < sheetContent.getColumnsCount(); columnIndex++) {
            Range range = sheet.getRange(rowIndex, columnIndex);
            if (sheetContent.isSameCell(rowIndex, columnIndex, getCellValue(range.getValue()))) continue;
            if (range.getFormula() != null) range.setFormula(null);
            range.setValue(getOdsValue(sheetContent.getCellValue(rowIndex, columnIndex)));
        }
    }

    /**
     * El valor ya con su tipo de celda para SODS: las horas van como Duration.
     */
    private Object getOdsValue(Object value) {
        if (value instanceof LocalTime time) return Duration.ofSeconds(time.toSecondOfDay());
        return value;
    }
}
