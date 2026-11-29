package modules.files.infrastructure.components;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.EmptyFileException;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.UnsupportedFileFormatException;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.util.RecordFormatException;

/**
 * Excel &lt;-&gt; celdas, con Apache POI: .xlsx (poi-ooxml) y .xls (poi, el formato de Excel 97-2003); WorkbookFactory
 * reconoce cual es por su contenido. Al leer, cada celda como Double, String, Boolean, fecha o null; una formula, por su
 * ultimo resultado guardado. Al escribir se cambia solo la hoja de la tabla y, en ella, solo las celdas cuyo valor ha
 * cambiado: las demas conservan formato y formula, y las otras hojas no se tocan. Excel recalcula al abrirlo.
 */
public final class ExcelWorkbookConverter {

    private static final String DATE_FORMAT = "yyyy-mm-dd";
    private static final String DATE_TIME_FORMAT = "yyyy-mm-dd hh:mm:ss";
    private static final String TIME_FORMAT = "hh:mm:ss";
    private static final double SECONDS_PER_DAY = 86400.0;

    private ExcelWorkbookConverter() {
    }

    public static ExcelWorkbookConverter getInstance() {
        return new ExcelWorkbookConverter();
    }

    /**
     * Cada hoja por su nombre, en el orden del libro, con sus filas de celdas desde la A1.
     * @throws IOException si no se puede leer o no es un libro de Excel (SpreadsheetReadException)
     */
    public Map<String, List<List<Object>>> getSheetsCells(InputStream inputStream) throws IOException {
        Map<String, List<List<Object>>> sheetsCells = new LinkedHashMap<>();
        try (Workbook workbook = getWorkbook(inputStream)) {
            for (Sheet sheet : workbook) {
                List<List<Object>> rowsCells = new ArrayList<>();
                for (int rowIndex = 0; rowIndex <= sheet.getLastRowNum(); rowIndex++) rowsCells.add(getRowCells(sheet.getRow(rowIndex)));
                sheetsCells.put(sheet.getSheetName(), rowsCells);
            }
        }
        return sheetsCells;
    }

    /**
     * El libro de source con la hoja de la tabla al dia, escrito en target (source no se cambia). Si la hoja ya no
     * esta en el libro, se crea.
     * @throws IOException si no se puede leer o escribir
     */
    public void writeSheet(InputStream source, OutputStream target, SpreadsheetSheetContent sheetContent) throws IOException {
        try (Workbook workbook = getWorkbook(source)) {
            Sheet sheet = workbook.getSheet(sheetContent.getSheetName());
            if (sheet == null) sheet = workbook.createSheet(sheetContent.getSheetName());
            Map<String, CellStyle> dateStyles = new HashMap<>();
            int rowsCount = sheetContent.getRowsCount();
            for (int rowIndex = 0; rowIndex < rowsCount; rowIndex++) writeRow(sheet, rowIndex, sheetContent, dateStyles);

            for (int rowIndex = sheet.getLastRowNum(); rowIndex >= rowsCount; rowIndex--) {
                Row row = sheet.getRow(rowIndex);
                if (row != null) sheet.removeRow(row);
            }
            for (int rowIndex = 0; rowIndex < rowsCount; rowIndex++) removeCellsFrom(sheet.getRow(rowIndex), sheetContent.getColumnsCount());
            workbook.setForceFormulaRecalculation(true);
            workbook.write(target);
        }
    }

    /**
     * Las excepciones no comprobadas de POI para un fichero que no es un libro valido pasan a ser un fichero ilegible.
     */
    private Workbook getWorkbook(InputStream inputStream) throws IOException {
        try {
            return WorkbookFactory.create(inputStream);
        }
        catch (EmptyFileException | EncryptedDocumentException | UnsupportedFileFormatException | POIXMLException | RecordFormatException e) {
            throw new SpreadsheetReadException(e.getMessage(), e);
        }
    }

    private List<Object> getRowCells(Row row) {
        List<Object> cells = new ArrayList<>();
        if (row == null) return cells;
        for (int columnIndex = 0; columnIndex < row.getLastCellNum(); columnIndex++) cells.add(getCellValue(row.getCell(columnIndex)));
        return cells;
    }

    /**
     * Una fecha sin hora es LocalDate; una hora sola (antes del dia 1 de Excel), LocalTime. Un texto vacio es null.
     */
    private Object getCellValue(Cell cell) {
        if (cell == null) return null;
        CellType cellType = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return switch (cellType) {
            case NUMERIC -> getNumericValue(cell);
            case STRING -> cell.getStringCellValue().isEmpty() ? null : cell.getStringCellValue();
            case BOOLEAN -> cell.getBooleanCellValue();
            case ERROR -> FormulaError.forInt(cell.getErrorCellValue()).getString();
            default -> null;
        };
    }

    private Object getNumericValue(Cell cell) {
        double number = cell.getNumericCellValue();
        if (!DateUtil.isCellDateFormatted(cell)) return number;
        LocalDateTime dateTime = cell.getLocalDateTimeCellValue();
        if (number >= 0 && number < 1) return dateTime.toLocalTime();
        return dateTime.toLocalTime().equals(LocalTime.MIDNIGHT) ? dateTime.toLocalDate() : dateTime;
    }

    private void writeRow(Sheet sheet, int rowIndex, SpreadsheetSheetContent sheetContent, Map<String, CellStyle> dateStyles) {
        Row row = sheet.getRow(rowIndex);
        for (int columnIndex = 0; columnIndex < sheetContent.getColumnsCount(); columnIndex++) {
            Cell cell = row == null ? null : row.getCell(columnIndex);
            if (sheetContent.isSameCell(rowIndex, columnIndex, getCellValue(cell))) continue;
            if (row == null) row = sheet.createRow(rowIndex);
            if (cell == null) cell = row.createCell(columnIndex);
            setCellValue(cell, sheetContent.getCellValue(rowIndex, columnIndex), dateStyles);
        }
    }

    /**
     * El valor ya con su tipo de celda (null, Boolean, Double, fecha o String). Una formula cuyo valor se ha cambiado
     * deja de serlo; el formato de la celda se conserva (una fecha nueva lo toma si no lo tenia).
     */
    private void setCellValue(Cell cell, Object value, Map<String, CellStyle> dateStyles) {
        if (cell.getCellType() == CellType.FORMULA) cell.removeFormula();
        if (value == null) {
            cell.setBlank();
            return;
        }
        if (value instanceof Boolean bool) {
            cell.setCellValue(bool);
            return;
        }
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
            return;
        }
        if (value instanceof Temporal temporal) {
            setDateValue(cell, temporal, dateStyles);
            return;
        }
        cell.setCellValue(String.valueOf(value));
    }

    private void setDateValue(Cell cell, Temporal temporal, Map<String, CellStyle> dateStyles) {
        String dateFormat = switch (temporal) {
            case LocalDate date -> {
                cell.setCellValue(date);
                yield DATE_FORMAT;
            }
            case LocalDateTime dateTime -> {
                cell.setCellValue(dateTime);
                yield DATE_TIME_FORMAT;
            }
            case LocalTime time -> {
                cell.setCellValue(time.toSecondOfDay() / SECONDS_PER_DAY);
                yield TIME_FORMAT;
            }
            default -> throw new IllegalArgumentException(String.valueOf(temporal));
        };
        if (DateUtil.isCellDateFormatted(cell)) return;
        Workbook workbook = cell.getSheet().getWorkbook();
        cell.setCellStyle(dateStyles.computeIfAbsent(dateFormat, format -> {
            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat(format));
            return cellStyle;
        }));
    }

    /**
     * Las celdas de las columnas que ya no tiene la tabla (borradas con SQL).
     */
    private void removeCellsFrom(Row row, int columnsCount) {
        if (row == null) return;
        for (int columnIndex = row.getLastCellNum() - 1; columnIndex >= columnsCount; columnIndex--) {
            Cell cell = row.getCell(columnIndex);
            if (cell != null) row.removeCell(cell);
        }
    }
}
