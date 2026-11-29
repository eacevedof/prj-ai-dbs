package modules.integration;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.github.miachm.sods.Sheet;
import com.github.miachm.sods.SpreadSheet;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.files.application.savefilesfolder.SaveFilesFolderDto;
import modules.files.application.savefilesfolder.SaveFilesFolderResultDto;
import modules.files.application.syncfilesfolder.SyncFilesFolderDto;
import modules.files.application.syncfilesfolder.SyncFilesFolderResultDto;
import modules.files.application.savefilesfolder.SaveFilesFolderService;
import modules.files.application.syncfilesfolder.SyncFilesFolderService;

/**
 * Motor "Ficheros" con hojas de calculo (feature 10), de punta a punta y sin servidor: un .xlsx de dos hojas, un .xls y
 * un .ods creados aqui con sus librerias se cargan (una tabla por hoja), se editan con SQL y se guardan en su formato;
 * solo cambia la hoja tocada y, en ella, las celdas tocadas (la formula y el formato de las demas siguen).
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
final class SpreadsheetFilesIntegrationTest extends AbstractTestCase {

    private static final String SESSION = "ctab-sheets:query-1";

    private static Path folder;
    private static String connectionUuid;

    @BeforeAll
    static void seedFolder() throws IOException {
        bootFreshDatabase("SpreadsheetFilesIntegrationTest");
        folder = Path.of("target", "files-sheets-it").toAbsolutePath();
        if (Files.isDirectory(folder)) {
            try (var paths = Files.list(folder)) {
                for (Path path : paths.toList()) Files.delete(path);
            }
        }
        Files.createDirectories(folder);
        writeSalesWorkbook(true);
        try (Workbook workbook = new HSSFWorkbook(); OutputStream outputStream = Files.newOutputStream(folder.resolve("stock.xls"))) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("Hoja1");
            addRow(sheet, 0, "sku", "qty");
            addRow(sheet, 1, "A", 3.0);
            addRow(sheet, 2, "B", 0.0);
            addRow(sheet, 3, "C", 8.0);
            workbook.write(outputStream);
        }
        Sheet inventory = new Sheet("Inventario", 3, 3);
        inventory.getRange(0, 0, 1, 3).setValues("item", "qty", "checked_at");
        inventory.getRange(1, 0, 1, 3).setValues("lapiz", 10.0, LocalDate.of(2026, 11, 1));
        inventory.getRange(2, 0, 1, 3).setValues("goma", 2.5, LocalDate.of(2026, 11, 2));
        SpreadSheet inventoryBook = new SpreadSheet();
        inventoryBook.appendSheet(inventory);
        inventoryBook.save(folder.resolve("inventario.ods").toFile());
        Files.writeString(folder.resolve("broken.xlsx"), "esto no es un libro", StandardCharsets.UTF_8);

        connectionUuid = String.valueOf(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(Primitives.of(
            "connectionName", "sheets-it", "dbEngine", "files", "databaseName", folder.toString()
        ))).getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    @AfterAll
    static void closeSessions() {
        TargetSessionFactory.getInstance().closeAll();
    }

    @Test
    @Order(1)
    void testEachSheetIsATableWithTypedColumns() throws SQLException {
        SyncFilesFolderResultDto firstSync = sync();
        SyncFilesFolderResultDto secondSync = sync();

        assertEquals(4, firstSync.getLoadedCount());
        assertEquals(1, firstSync.getErrors().size());
        assertTrue(firstSync.getErrors().getFirst().contains("broken.xlsx"));
        assertEquals(0, secondSync.getLoadedCount());
        assertEquals(4, secondSync.getUnchangedCount());
        assertEquals("integer", getValue("SELECT typeof(id) FROM ventas_Clientes WHERE name = 'Ana'"));
        assertEquals("real", getValue("SELECT typeof(price) FROM ventas_Clientes WHERE id = 1"));
        assertEquals("007", getValue("SELECT code FROM ventas_Clientes WHERE id = 1"));
        assertEquals("2026-11-28", getValue("SELECT born FROM ventas_Clientes WHERE id = 1"));
        assertEquals("2026-11-28 10:30:00", getValue("SELECT born FROM ventas_Clientes WHERE id = 2"));
        assertEquals("1", getValue("SELECT active FROM ventas_Clientes WHERE id = 1"));
        assertEquals("3", getValue("SELECT double_price FROM ventas_Clientes WHERE id = 1"));
        assertEquals("1", getValue("SELECT COUNT(*) FROM ventas_Pedidos_2026"));
        assertEquals("3", getValue("SELECT COUNT(*) FROM stock"));
        assertEquals("2026-11-02", getValue("SELECT checked_at FROM inventario WHERE item = 'goma'"));
        assertEquals("2.5", getValue("SELECT qty FROM inventario WHERE item = 'goma'"));
    }

    @Test
    @Order(2)
    void testSaveRewritesOnlyTheChangedSheetAndCells() throws SQLException, IOException {
        execute("UPDATE ventas_Clientes SET name = 'Bea', born = '2026-12-01' WHERE id = 2");

        SaveFilesFolderResultDto firstSave = save();
        SyncFilesFolderResultDto syncAfterSave = sync();

        assertEquals(List.of("ventas.xlsx"), firstSave.getSavedFileNames());
        assertEquals(List.of(), firstSave.getCreatedFileNames());
        assertEquals(0, syncAfterSave.getLoadedCount());
        try (InputStream inputStream = Files.newInputStream(folder.resolve("ventas.xlsx")); Workbook workbook = WorkbookFactory.create(inputStream)) {
            org.apache.poi.ss.usermodel.Sheet clients = workbook.getSheet("Clientes");
            assertEquals("Bea", clients.getRow(2).getCell(1).getStringCellValue());
            Cell born = clients.getRow(2).getCell(4);
            assertTrue(DateUtil.isCellDateFormatted(born));
            assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), born.getLocalDateTimeCellValue());
            assertEquals(CellType.FORMULA, clients.getRow(1).getCell(6).getCellType());
            assertEquals(CellType.STRING, clients.getRow(1).getCell(3).getCellType());
            assertEquals(9.5, workbook.getSheet("Pedidos 2026").getRow(1).getCell(1).getNumericCellValue());
        }
    }

    @Test
    @Order(3)
    void testOdsAndXlsAreSavedInTheirFormat() throws SQLException, IOException {
        execute("UPDATE inventario SET qty = 12 WHERE item = 'lapiz'");
        execute("INSERT INTO inventario (item, qty, checked_at) VALUES ('regla', 1, '2026-11-30')");
        execute("DELETE FROM stock WHERE sku = 'B'");

        SaveFilesFolderResultDto save = save();

        assertEquals(List.of("inventario.ods", "stock.xls"), save.getSavedFileNames());
        Sheet inventory = new SpreadSheet(folder.resolve("inventario.ods").toFile()).getSheet("Inventario");
        assertEquals(12.0, inventory.getRange(1, 1).getValue());
        assertEquals("regla", inventory.getRange(3, 0).getValue());
        assertEquals(LocalDate.of(2026, 11, 30), inventory.getRange(3, 2).getValue());
        try (InputStream inputStream = Files.newInputStream(folder.resolve("stock.xls")); Workbook workbook = WorkbookFactory.create(inputStream)) {
            org.apache.poi.ss.usermodel.Sheet stock = workbook.getSheetAt(0);
            assertEquals(2, stock.getLastRowNum());
            assertEquals("C", stock.getRow(2).getCell(0).getStringCellValue());
        }
    }

    @Test
    @Order(4)
    void testSheetRemovedOnDiskDropsItsTable() throws SQLException, IOException {
        writeSalesWorkbook(false);

        SyncFilesFolderResultDto sync = sync();

        assertEquals(1, sync.getLoadedCount());
        assertEquals(1, sync.getRemovedCount());
        assertEquals("0", getValue("SELECT COUNT(*) FROM sqlite_master WHERE name = 'ventas_Pedidos_2026'"));
        assertEquals("Bob", getValue("SELECT name FROM ventas_Clientes WHERE id = 2"));
    }

    /**
     * ventas.xlsx: Clientes (numeros, texto que parece numero, fechas, booleanos y una formula ya calculada) y, si se
     * pide, Pedidos 2026.
     */
    private static void writeSalesWorkbook(boolean hasOrders) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); OutputStream outputStream = Files.newOutputStream(folder.resolve("ventas.xlsx"))) {
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
            org.apache.poi.ss.usermodel.Sheet clients = workbook.createSheet("Clientes");
            addRow(clients, 0, "id", "name", "price", "code", "born", "active", "double_price");
            Row ana = addRow(clients, 1, 1.0, "Ana", 1.5, "007", null, true, null);
            ana.createCell(4).setCellValue(LocalDate.of(2026, 11, 28));
            ana.getCell(4).setCellStyle(dateStyle);
            ana.createCell(6).setCellFormula("C2*2");
            Row bob = addRow(clients, 2, 2.0, "Bob", 10.25, "010", null, false, null);
            bob.createCell(4).setCellValue(LocalDateTime.of(2026, 11, 28, 10, 30));
            bob.getCell(4).setCellStyle(dateStyle);
            bob.createCell(6).setCellFormula("C3*2");
            if (hasOrders) {
                org.apache.poi.ss.usermodel.Sheet orders = workbook.createSheet("Pedidos 2026");
                addRow(orders, 0, "id", "total");
                addRow(orders, 1, 1.0, 9.5);
            }
            workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
            workbook.write(outputStream);
        }
    }

    private static Row addRow(org.apache.poi.ss.usermodel.Sheet sheet, int rowIndex, Object... values) {
        Row row = sheet.createRow(rowIndex);
        for (int columnIndex = 0; columnIndex < values.length; columnIndex++) {
            Object value = values[columnIndex];
            if (value == null) continue;
            Cell cell = row.createCell(columnIndex);
            if (value instanceof Double number) cell.setCellValue(number);
            else if (value instanceof Boolean bool) cell.setCellValue(bool);
            else cell.setCellValue(String.valueOf(value));
        }
        return row;
    }

    private SyncFilesFolderResultDto sync() throws SQLException {
        return SyncFilesFolderService.getInstance().invoke(SyncFilesFolderDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION, "isReloadForced", false
        )));
    }

    private SaveFilesFolderResultDto save() throws SQLException, IOException {
        return SaveFilesFolderService.getInstance().invoke(SaveFilesFolderDto.fromPrimitives(Map.of(
            "connectionUuid", connectionUuid, "sessionKey", SESSION
        )));
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = getPdo().createStatement()) {
            statement.execute(sql);
        }
    }

    private String getValue(String sql) throws SQLException {
        try (Statement statement = getPdo().createStatement(); ResultSet resultSet = statement.executeQuery(sql)) {
            return resultSet.next() ? resultSet.getString(1) : null;
        }
    }

    private Connection getPdo() {
        return TargetSessionFactory.getInstance().getSession(connectionUuid, SESSION);
    }
}
