package modules.files.application.syncfilesfolder;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.bson.BSONException;
import org.bson.json.JsonParseException;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import static core.config.Global.__;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.files.domain.enums.FilesColumnKindEnum;
import modules.files.domain.enums.FilesConfigEnum;
import modules.files.domain.enums.FilesFormatEnum;
import modules.files.domain.enums.FilesKeyEnum;
import modules.files.domain.enums.FilesMessageEnum;
import modules.files.domain.entities.FileTableEntity;
import modules.files.domain.services.CsvTableReader;
import modules.files.domain.services.FileTableNameBuilder;
import modules.files.domain.services.FileTableStateBuilder;
import modules.files.domain.services.FilesConnectionChecker;
import modules.files.domain.services.JsonTableBuilder;
import modules.files.domain.services.SpreadsheetTableBuilder;
import modules.files.domain.services.TableRowsDigester;
import modules.files.domain.services.TextLayoutDetector;
import modules.files.infrastructure.components.JsonTableConverter;
import modules.files.infrastructure.factories.WorkingTablesRepositoryFactory;
import modules.files.infrastructure.repositories.FileTablesReaderSqliteRepository;
import modules.files.infrastructure.repositories.FileTablesWriterSqliteRepository;
import modules.files.infrastructure.repositories.FilesReaderDiskRepository;
import modules.files.infrastructure.repositories.WorkingTablesReaderJdbcRepository;
import modules.files.infrastructure.repositories.WorkingTablesWriterJdbcRepository;
import modules.files.domain.exceptions.FilesException;
import modules.files.infrastructure.components.JsonLineParseException;
import modules.files.infrastructure.components.SpreadsheetReadException;

/**
 * Motor "Ficheros", al abrir la conexion (o "Recargar desde ficheros"): cada CSV o JSON de la carpeta pasa a ser una
 * tabla del SQLite de trabajo, y cada hoja de un .xlsx, .xls u .ods tambien (&lt;fichero&gt; si el libro tiene una sola
 * hoja, &lt;fichero&gt;_&lt;hoja&gt; si tiene varias; el nombre ya dado no cambia aunque luego se anadan hojas). Solo se
 * cargan los nuevos y los que cambiaron en disco desde la ultima vez (un libro cambiado recarga todas sus hojas): los
 * demas se quedan como estan, con lo que se haya editado y aun no se haya guardado. Las tablas de ficheros (u hojas) que
 * ya no estan se quitan.
 * <p>
 * Excepcion declarada a "los servicios no capturan": un fichero ilegible o con JSON roto no impide cargar los demas;
 * su error se devuelve en el resultado.
 */
public final class SyncFilesFolderService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final FilesConnectionChecker filesConnectionChecker;
    private final FilesReaderDiskRepository filesReaderDiskRepository;
    private final FileTablesReaderSqliteRepository fileTablesReaderSqliteRepository;
    private final FileTablesWriterSqliteRepository fileTablesWriterSqliteRepository;
    private final DateTimer dateTimer;
    private final SpreadsheetTableBuilder spreadsheetTableBuilder;
    private final CsvTableReader csvTableReader;
    private final JsonTableConverter jsonTableConverter;
    private final JsonTableBuilder jsonTableBuilder;
    private final TextLayoutDetector textLayoutDetector;
    private final FileTableNameBuilder fileTableNameBuilder;
    private final FileTableStateBuilder fileTableStateBuilder;
    private final TableRowsDigester tableRowsDigester;
    private final WorkingTablesRepositoryFactory workingTablesRepositoryFactory;
    private SyncFilesFolderDto syncFilesFolderDto;

    private SyncFilesFolderService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.filesConnectionChecker = FilesConnectionChecker.getInstance();
        this.filesReaderDiskRepository = FilesReaderDiskRepository.getInstance();
        this.fileTablesReaderSqliteRepository = FileTablesReaderSqliteRepository.getInstance();
        this.fileTablesWriterSqliteRepository = FileTablesWriterSqliteRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
        this.spreadsheetTableBuilder = SpreadsheetTableBuilder.getInstance();
        this.csvTableReader = CsvTableReader.getInstance();
        this.jsonTableConverter = JsonTableConverter.getInstance();
        this.jsonTableBuilder = JsonTableBuilder.getInstance();
        this.textLayoutDetector = TextLayoutDetector.getInstance();
        this.fileTableNameBuilder = FileTableNameBuilder.getInstance();
        this.fileTableStateBuilder = FileTableStateBuilder.getInstance();
        this.tableRowsDigester = TableRowsDigester.getInstance();
        this.workingTablesRepositoryFactory = WorkingTablesRepositoryFactory.getInstance();
    }

    public static SyncFilesFolderService getInstance() {
        return new SyncFilesFolderService();
    }

    /**
     * @throws FilesException
     * @throws SQLException si el SQLite de trabajo falla
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public SyncFilesFolderResultDto invoke(SyncFilesFolderDto syncFilesFolderDto) throws SQLException {
        this.syncFilesFolderDto = syncFilesFolderDto;
        failIfWrongInput();
        String connectionUuid = syncFilesFolderDto.getConnectionUuid();
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(connectionUuid);
        filesConnectionChecker.failIfNotFilesConnection(connectionEntity, connectionUuid);
        // la ruta es una carpeta (cada fichero, una tabla) o un fichero concreto (solo esa tabla)
        String filesPath = connectionEntity.getDatabaseName();
        if (!filesReaderDiskRepository.isFolderOrDataFile(filesPath)) {
            throw FilesException.notFoundCustom(__(FilesMessageEnum.FOLDER_X_NOT_FOUND, filesPath));
        }
        String folder = filesReaderDiskRepository.getFolder(filesPath);

        WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository = workingTablesRepositoryFactory.getReaderRepository(connectionUuid, syncFilesFolderDto.getSessionKey());
        WorkingTablesWriterJdbcRepository workingTablesWriterJdbcRepository = workingTablesRepositoryFactory.getWriterRepository(connectionUuid, syncFilesFolderDto.getSessionKey());

        // cada fichero con sus tablas cargadas: una, o una por hoja en una hoja de calculo
        Map<String, List<Map<String, Object>>> savedTablesByFile = new HashMap<>();
        for (Map<String, Object> savedTable : fileTablesReaderSqliteRepository.getFileTables(connectionUuid)) {
            savedTablesByFile.computeIfAbsent(getTrimmedString(savedTable.get(FilesKeyEnum.FILE_NAME)), fileName -> new ArrayList<>()).add(savedTable);
        }
        Set<String> workingLowerNames = new HashSet<>();
        for (String tableName : workingTablesReaderJdbcRepository.getTableNames()) workingLowerNames.add(tableName.toLowerCase(Locale.ROOT));
        Set<String> usedLowerNames = new HashSet<>(workingLowerNames);
        for (List<Map<String, Object>> savedTables : savedTablesByFile.values()) {
            for (Map<String, Object> savedTable : savedTables) usedLowerNames.add(getTrimmedString(savedTable.get(FilesKeyEnum.TABLE_NAME)).toLowerCase(Locale.ROOT));
        }

        int loadedCount = 0;
        int unchangedCount = 0;
        int removedCount = 0;
        List<String> errors = new ArrayList<>();
        String loadedAt = dateTimer.getNowDt();
        for (Map<String, Object> dataFile : filesReaderDiskRepository.getDataFiles(filesPath)) {
            String fileName = getTrimmedString(dataFile.get(FilesKeyEnum.FILE_NAME));
            List<Map<String, Object>> savedTables = savedTablesByFile.remove(fileName);
            if (savedTables == null) savedTables = List.of();
            if (!syncFilesFolderDto.isReloadForced() && isUnchanged(savedTables, dataFile, workingLowerNames)) {
                unchangedCount += savedTables.size();
                continue;
            }
            List<FileTableEntity> fileTableEntities;
            try {
                fileTableEntities = getFileTables(folder, fileName);
            }
            // cada error dice el fichero y, si se sabe, la linea: los demas ficheros se cargan igual (y las tablas que ya
            // tenia este se quedan como estaban)
            catch (CharacterCodingException e) {
                errors.add(__(FilesMessageEnum.FILE_X_NOT_UTF8, fileName));
                continue;
            }
            catch (SpreadsheetReadException e) {
                errors.add(__(FilesMessageEnum.SPREADSHEET_X_NOT_READABLE, fileName));
                continue;
            }
            catch (IOException e) {
                errors.add(__(FilesMessageEnum.FILE_X_UNREADABLE_X, fileName, e.getMessage()));
                continue;
            }
            catch (JsonLineParseException e) {
                errors.add(__(FilesMessageEnum.JSON_X_WRONG_AT_LINE_X_X, fileName, e.getLineNumber(), e.getDetail()));
                continue;
            }
            catch (JsonParseException | BSONException e) {
                errors.add(__(FilesMessageEnum.JSON_X_WRONG_X, fileName, e.getMessage()));
                continue;
            }
            if (fileTableEntities == null) {
                errors.add(__(FilesMessageEnum.JSON_X_NOT_ROWS, fileName));
                continue;
            }
            Map<String, Map<String, Object>> savedTablesBySheet = new HashMap<>();
            for (Map<String, Object> savedTable : savedTables) savedTablesBySheet.put(getUntrimmedString(savedTable.get(FilesKeyEnum.SHEET_NAME)), savedTable);
            for (FileTableEntity fileTableEntity : fileTableEntities) {
                Map<String, Object> savedTable = savedTablesBySheet.remove(fileTableEntity.getSheetName());
                String tableName = savedTable != null
                    ? getTrimmedString(savedTable.get(FilesKeyEnum.TABLE_NAME))
                    : getNewTableName(fileName, fileTableEntity.getSheetName(), fileTableEntities.size(), usedLowerNames);
                usedLowerNames.add(tableName.toLowerCase(Locale.ROOT));
                loadTable(workingTablesReaderJdbcRepository, workingTablesWriterJdbcRepository, connectionUuid, tableName, fileName, fileTableEntity, dataFile, loadedAt);
                loadedCount++;
            }
            // las hojas que ya no tiene el libro
            removedCount += removeTables(workingTablesWriterJdbcRepository, connectionUuid, savedTablesBySheet.values());
        }

        for (List<Map<String, Object>> goneTables : savedTablesByFile.values()) {
            removedCount += removeTables(workingTablesWriterJdbcRepository, connectionUuid, goneTables);
        }
        return SyncFilesFolderResultDto.fromPrimitives(Primitives.of(
            "loadedCount", loadedCount,
            "unchangedCount", unchangedCount,
            "removedCount", removedCount,
            "errors", errors
        ));
    }

    /**
     * Ya cargado (todas sus tablas), con la misma fecha y tamano en disco y sus tablas aun en el SQLite de trabajo.
     */
    private boolean isUnchanged(List<Map<String, Object>> savedTables, Map<String, Object> dataFile, Set<String> workingLowerNames) {
        if (savedTables.isEmpty()) return false;
        for (Map<String, Object> savedTable : savedTables) {
            if (!workingLowerNames.contains(getTrimmedString(savedTable.get(FilesKeyEnum.TABLE_NAME)).toLowerCase(Locale.ROOT))) return false;
            boolean isSameFile = getTrimmedString(savedTable.get(FilesKeyEnum.FILE_MTIME)).equals(getTrimmedString(dataFile.get(FilesKeyEnum.FILE_MTIME)))
                && getTrimmedString(savedTable.get(FilesKeyEnum.FILE_SIZE)).equals(getTrimmedString(dataFile.get(FilesKeyEnum.FILE_SIZE)));
            if (!isSameFile) return false;
        }
        return true;
    }

    /**
     * Las tablas de un fichero: una si es de texto, una por hoja si es una hoja de calculo. null si es un JSON que no es
     * una lista de objetos.
     * @throws IOException si no se puede leer (SpreadsheetReadException: no es una hoja de calculo valida)
     */
    private List<FileTableEntity> getFileTables(String folder, String fileName) throws IOException {
        String extension = filesReaderDiskRepository.getExtension(fileName);
        String format = FilesFormatEnum.FORMATS_BY_EXTENSION.get(extension);
        if (FilesFormatEnum.SPREADSHEET_FORMATS.contains(format)) {
            List<FileTableEntity> fileTableEntities = new ArrayList<>();
            for (Map.Entry<String, List<List<Object>>> sheetCells : filesReaderDiskRepository.getSheetsCells(folder, fileName, format).entrySet()) {
                fileTableEntities.add(spreadsheetTableBuilder.getTable(format, sheetCells.getKey(), sheetCells.getValue()));
            }
            return fileTableEntities;
        }
        String text = filesReaderDiskRepository.getText(folder, fileName);
        FileTableEntity fileTableEntity = FilesFormatEnum.CSV.equals(format)
            ? csvTableReader.getTable(text, extension)
            : getJsonTable(text, format);
        return fileTableEntity == null ? null : List.of(fileTableEntity);
    }

    /**
     * null si el JSON no es una lista de objetos.
     * @throws JsonLineParseException si no es JSON valido (con la linea)
     */
    private FileTableEntity getJsonTable(String text, String format) {
        JsonTableConverter.JsonDocuments jsonDocuments = jsonTableConverter.getDocuments(textLayoutDetector.getBody(text), FilesFormatEnum.JSON_ARRAY.equals(format));
        if (jsonDocuments == null) return null;
        return jsonTableBuilder.getTable(
            jsonDocuments.isArray(), jsonDocuments.documents(), jsonDocuments.nestedJsonKeys(), textLayoutDetector.getLineSeparator(text), textLayoutDetector.hasBom(text)
        );
    }

    /**
     * Un fichero de texto o un libro de una sola hoja: el nombre del fichero; una hoja de un libro con varias,
     * &lt;fichero&gt;_&lt;hoja&gt;.
     */
    private String getNewTableName(String fileName, String sheetName, int fileTablesCount, Set<String> usedLowerNames) {
        if (fileTablesCount > 1) return fileTableNameBuilder.getSheetTableName(fileName, sheetName, usedLowerNames);
        return fileTableNameBuilder.getTableName(fileName, usedLowerNames);
    }

    /**
     * La tabla de nuevo en el SQLite de trabajo y lo que se sabe de ella, con su huella tal como quedo.
     */
    private void loadTable(
        WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository, WorkingTablesWriterJdbcRepository workingTablesWriterJdbcRepository,
        String connectionUuid, String tableName, String fileName, FileTableEntity fileTableEntity, Map<String, Object> dataFile, String loadedAt
    ) throws SQLException {
        List<String> sqlTypes = new ArrayList<>();
        for (String columnKind : fileTableEntity.getColumnKinds()) sqlTypes.add(FilesColumnKindEnum.SQLITE_TYPES.get(columnKind));
        workingTablesWriterJdbcRepository.replaceTable(tableName, FilesConfigEnum.ROW_COLUMN, fileTableEntity.getColumnNames(), sqlTypes, fileTableEntity.getRows());
        fileTablesWriterSqliteRepository.saveFileTable(fileTableStateBuilder.getFileTableState(
            connectionUuid, tableName, fileName, fileTableEntity, dataFile, getRowsDigest(workingTablesReaderJdbcRepository, tableName), loadedAt
        ));
    }

    private int removeTables(WorkingTablesWriterJdbcRepository workingTablesWriterJdbcRepository, String connectionUuid, Iterable<Map<String, Object>> goneTables) throws SQLException {
        int removedCount = 0;
        for (Map<String, Object> goneTable : goneTables) {
            String tableName = getTrimmedString(goneTable.get(FilesKeyEnum.TABLE_NAME));
            workingTablesWriterJdbcRepository.dropTable(tableName);
            fileTablesWriterSqliteRepository.deleteFileTable(connectionUuid, tableName);
            removedCount++;
        }
        return removedCount;
    }

    /**
     * La huella de la tabla tal como quedo en SQLite (sin la columna clave): la que se compara al guardar.
     */
    private String getRowsDigest(WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository, String tableName) throws SQLException {
        return tableRowsDigester.getDigest(
            workingTablesReaderJdbcRepository.getDataColumnNames(tableName), workingTablesReaderJdbcRepository.getDataRows(tableName)
        );
    }

    /**
     * @throws FilesException
     */
    private void failIfWrongInput() {
        if (syncFilesFolderDto.getConnectionUuid().isEmpty()) {
            throw FilesException.badRequestCustom(__(FilesMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (syncFilesFolderDto.getSessionKey().isEmpty()) {
            throw FilesException.badRequestCustom(__(FilesMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
