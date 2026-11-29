package modules.files.infrastructure.repositories;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import modules.files.domain.enums.FilesColumnKindEnum;
import modules.files.domain.enums.FilesFormatEnum;
import modules.files.domain.entities.FileTableEntity;
import modules.files.domain.services.SpreadsheetTableBuilder;
import modules.files.infrastructure.components.ExcelWorkbookConverter;
import modules.files.infrastructure.components.OdsWorkbookConverter;
import modules.files.infrastructure.components.SpreadsheetSheetContent;

/**
 * Escribe un fichero de la carpeta sin dejarlo a medias: primero a un temporal junto a el y luego lo sustituye de un
 * golpe. Si algo falla, el fichero de antes sigue intacto y el temporal se borra (antes se quedaba en la carpeta).
 */
public final class FilesWriterDiskRepository {

    private static final String TEMP_SUFFIX = ".aidbs-tmp";

    private FilesWriterDiskRepository() {
    }

    public static FilesWriterDiskRepository getInstance() {
        return new FilesWriterDiskRepository();
    }

    /**
     * @throws IOException si no se puede escribir
     */
    public void writeText(String folder, String fileName, String text) throws IOException {
        Path filePath = Path.of(folder, fileName);
        Path tempPath = Path.of(folder, fileName + TEMP_SUFFIX);
        try {
            Files.writeString(tempPath, text, StandardCharsets.UTF_8);
            Files.move(tempPath, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        finally {
            Files.deleteIfExists(tempPath);
        }
    }

    /**
     * La hoja de la tabla (FileTableEntity.getSheetName) dentro de su libro .xlsx, .xls u .ods: se lee el libro entero,
     * se cambia esa hoja y se escribe el libro, con las demas hojas como estaban.
     * @throws IOException si no se puede leer o escribir
     */
    public void writeSheet(String folder, String fileName, FileTableEntity fileTableEntity) throws IOException {
        Path filePath = Path.of(folder, fileName);
        Path tempPath = Path.of(folder, fileName + TEMP_SUFFIX);
        try {
            try (InputStream source = Files.newInputStream(filePath); OutputStream target = Files.newOutputStream(tempPath)) {
                if (FilesFormatEnum.ODS.equals(fileTableEntity.getFormat())) OdsWorkbookConverter.getInstance().writeSheet(source, target, getSheetContent(fileTableEntity));
                else ExcelWorkbookConverter.getInstance().writeSheet(source, target, getSheetContent(fileTableEntity));
            }
            Files.move(tempPath, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        finally {
            Files.deleteIfExists(tempPath);
        }
    }

    /**
     * La tabla como celdas de su hoja: la cabecera (fila 0, texto) y las filas, cada valor de SQLite con el tipo de su
     * columna (SpreadsheetTableBuilder decide el valor de la celda y si la que ya hay tiene el mismo dato).
     */
    private SpreadsheetSheetContent getSheetContent(FileTableEntity fileTableEntity) {
        SpreadsheetTableBuilder spreadsheetTableBuilder = SpreadsheetTableBuilder.getInstance();
        List<String> columnNames = fileTableEntity.getColumnNames();
        List<String> columnKinds = fileTableEntity.getColumnKinds();
        List<List<Object>> rows = fileTableEntity.getRows();
        return new SpreadsheetSheetContent() {
            @Override
            public String getSheetName() {
                return fileTableEntity.getSheetName();
            }

            @Override
            public int getRowsCount() {
                return rows.size() + 1;
            }

            @Override
            public int getColumnsCount() {
                return columnKinds.size();
            }

            @Override
            public Object getCellValue(int rowIndex, int columnIndex) {
                return spreadsheetTableBuilder.getCellValue(getTableValue(rowIndex, columnIndex), getKind(rowIndex, columnIndex));
            }

            @Override
            public boolean isSameCell(int rowIndex, int columnIndex, Object cell) {
                return spreadsheetTableBuilder.isSameCell(cell, getTableValue(rowIndex, columnIndex), getKind(rowIndex, columnIndex));
            }

            private Object getTableValue(int rowIndex, int columnIndex) {
                List<?> values = rowIndex == 0 ? columnNames : rows.get(rowIndex - 1);
                return columnIndex < values.size() ? values.get(columnIndex) : null;
            }

            private String getKind(int rowIndex, int columnIndex) {
                return rowIndex == 0 ? FilesColumnKindEnum.STRING : columnKinds.get(columnIndex);
            }
        };
    }
}
