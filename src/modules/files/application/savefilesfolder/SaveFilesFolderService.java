package modules.files.application.savefilesfolder;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.files.domain.enums.FilesColumnKindEnum;
import modules.files.domain.enums.FilesConfigEnum;
import modules.files.domain.enums.FilesFormatEnum;
import modules.files.domain.enums.FilesKeyEnum;
import modules.files.domain.enums.FilesMessageEnum;
import modules.files.domain.entities.FileTableEntity;
import modules.files.domain.services.CsvTableWriter;
import modules.files.domain.services.FileTableStateBuilder;
import modules.files.domain.services.FilesConnectionChecker;
import modules.files.domain.services.JsonTableBuilder;
import modules.files.domain.services.TableRowsDigester;
import modules.files.infrastructure.components.JsonTableConverter;
import modules.files.infrastructure.factories.WorkingTablesRepositoryFactory;
import modules.files.infrastructure.repositories.FileTablesReaderSqliteRepository;
import modules.files.infrastructure.repositories.FileTablesWriterSqliteRepository;
import modules.files.infrastructure.repositories.FilesReaderDiskRepository;
import modules.files.infrastructure.repositories.FilesWriterDiskRepository;
import modules.files.infrastructure.repositories.WorkingTablesReaderJdbcRepository;
import modules.files.domain.exceptions.FilesException;

/**
 * "Guardar en ficheros": cada tabla cargada que ha cambiado desde que se cargo (o se guardo) vuelve a su fichero, en
 * su formato y con su separador, saltos de linea y BOM; las que no cambiaron no se tocan. Una tabla creada con SQL
 * (CREATE TABLE) se guarda como &lt;tabla&gt;.csv nuevo, sin pisar nunca un fichero que ya exista. Una tabla cargada
 * que se ha borrado no borra su fichero. La tabla de una hoja de calculo reescribe solo su hoja (y en ella solo las
 * celdas que cambiaron); las demas hojas del libro quedan como estaban.
 */
public final class SaveFilesFolderService {

    private static final String NEW_FILE_DELIMITER = ",";

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final FilesConnectionChecker filesConnectionChecker;
    private final FilesReaderDiskRepository filesReaderDiskRepository;
    private final FilesWriterDiskRepository filesWriterDiskRepository;
    private final FileTablesReaderSqliteRepository fileTablesReaderSqliteRepository;
    private final FileTablesWriterSqliteRepository fileTablesWriterSqliteRepository;
    private final DateTimer dateTimer;
    private final TableRowsDigester tableRowsDigester;
    private final FileTableStateBuilder fileTableStateBuilder;
    private final JsonTableConverter jsonTableConverter;
    private final JsonTableBuilder jsonTableBuilder;
    private final CsvTableWriter csvTableWriter;
    private final WorkingTablesRepositoryFactory workingTablesRepositoryFactory;
    private SaveFilesFolderDto saveFilesFolderDto;

    private SaveFilesFolderService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.filesConnectionChecker = FilesConnectionChecker.getInstance();
        this.filesReaderDiskRepository = FilesReaderDiskRepository.getInstance();
        this.filesWriterDiskRepository = FilesWriterDiskRepository.getInstance();
        this.fileTablesReaderSqliteRepository = FileTablesReaderSqliteRepository.getInstance();
        this.fileTablesWriterSqliteRepository = FileTablesWriterSqliteRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
        this.tableRowsDigester = TableRowsDigester.getInstance();
        this.fileTableStateBuilder = FileTableStateBuilder.getInstance();
        this.jsonTableConverter = JsonTableConverter.getInstance();
        this.jsonTableBuilder = JsonTableBuilder.getInstance();
        this.csvTableWriter = CsvTableWriter.getInstance();
        this.workingTablesRepositoryFactory = WorkingTablesRepositoryFactory.getInstance();
    }

    public static SaveFilesFolderService getInstance() {
        return new SaveFilesFolderService();
    }

    /**
     * @throws FilesException
     * @throws SQLException si el SQLite de trabajo falla
     * @throws IOException si un fichero no se puede escribir (los anteriores ya quedaron guardados)
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public SaveFilesFolderResultDto invoke(SaveFilesFolderDto saveFilesFolderDto) throws SQLException, IOException {
        this.saveFilesFolderDto = saveFilesFolderDto;
        failIfWrongInput();
        String connectionUuid = saveFilesFolderDto.getConnectionUuid();
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(connectionUuid);
        filesConnectionChecker.failIfNotFilesConnection(connectionEntity, connectionUuid);
        // la ruta es una carpeta (cada fichero, una tabla) o un fichero concreto (solo esa tabla)
        String filesPath = connectionEntity.getDatabaseName();
        if (!filesReaderDiskRepository.isFolderOrDataFile(filesPath)) {
            throw FilesException.notFoundCustom(__(FilesMessageEnum.FOLDER_X_NOT_FOUND, filesPath));
        }
        String folder = filesReaderDiskRepository.getFolder(filesPath);

        WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository = workingTablesRepositoryFactory.getReaderRepository(connectionUuid, saveFilesFolderDto.getSessionKey());
        Map<String, String> workingTablesByLowerName = new HashMap<>();
        for (String tableName : workingTablesReaderJdbcRepository.getTableNames()) workingTablesByLowerName.put(tableName.toLowerCase(Locale.ROOT), tableName);

        List<String> savedFileNames = new ArrayList<>();
        int unchangedCount = 0;
        String savedAt = dateTimer.getNowDt();
        Set<String> knownLowerTables = new HashSet<>();
        for (Map<String, Object> savedTable : fileTablesReaderSqliteRepository.getFileTables(connectionUuid)) {
            String tableName = getTrimmedString(savedTable.get(FilesKeyEnum.TABLE_NAME));
            knownLowerTables.add(tableName.toLowerCase(Locale.ROOT));
            if (!workingTablesByLowerName.containsKey(tableName.toLowerCase(Locale.ROOT))) continue;

            FileTableEntity fileTableEntity = getChangedTable(workingTablesReaderJdbcRepository, tableName, savedTable);
            if (fileTableEntity == null) {
                unchangedCount++;
                continue;
            }
            String fileName = getTrimmedString(savedTable.get(FilesKeyEnum.FILE_NAME));
            writeTable(connectionUuid, folder, tableName, fileName, fileTableEntity, savedAt);
            // un libro con varias hojas cambiadas sale una vez
            if (!savedFileNames.contains(fileName)) savedFileNames.add(fileName);
        }

        List<String> createdFileNames = new ArrayList<>();
        Set<String> folderLowerFileNames = new HashSet<>();
        for (Map<String, Object> dataFile : filesReaderDiskRepository.getDataFiles(folder)) {
            folderLowerFileNames.add(getTrimmedString(dataFile.get(FilesKeyEnum.FILE_NAME)).toLowerCase(Locale.ROOT));
        }
        for (Map.Entry<String, String> workingTable : workingTablesByLowerName.entrySet()) {
            if (knownLowerTables.contains(workingTable.getKey())) continue;
            String fileName = workingTable.getValue() + "." + DbEngineEnum.FILES_EXTENSION_CSV;
            if (folderLowerFileNames.contains(fileName.toLowerCase(Locale.ROOT))) continue;
            writeTable(connectionUuid, folder, workingTable.getValue(), fileName, getNewCsvTable(workingTablesReaderJdbcRepository, workingTable.getValue()), savedAt);
            createdFileNames.add(fileName);
        }
        return SaveFilesFolderResultDto.fromPrimitives(Primitives.of(
            "savedFileNames", savedFileNames,
            "createdFileNames", createdFileNames,
            "unchangedCount", unchangedCount
        ));
    }

    /**
     * La tabla lista para escribir, o null si su huella es la de cuando se cargo. Una columna anadida con SQL va como
     * texto.
     */
    private FileTableEntity getChangedTable(WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository, String tableName, Map<String, Object> savedTable) throws SQLException {
        List<String> dataColumnNames = workingTablesReaderJdbcRepository.getDataColumnNames(tableName);
        List<List<Object>> dataRows = workingTablesReaderJdbcRepository.getDataRows(tableName);
        String rowsDigest = tableRowsDigester.getDigest(dataColumnNames, dataRows);
        if (rowsDigest.equals(getTrimmedString(savedTable.get(FilesKeyEnum.ROWS_DIGEST)))) return null;

        List<String> savedNames = fileTableStateBuilder.getList(savedTable.get(FilesKeyEnum.COLUMN_NAMES));
        List<String> savedKinds = fileTableStateBuilder.getList(savedTable.get(FilesKeyEnum.COLUMN_KINDS));
        Map<String, String> kindsByLowerName = new HashMap<>();
        for (int i = 0; i < savedNames.size() && i < savedKinds.size(); i++) kindsByLowerName.put(savedNames.get(i).toLowerCase(Locale.ROOT), savedKinds.get(i));
        List<String> columnKinds = new ArrayList<>();
        for (String columnName : dataColumnNames) columnKinds.add(kindsByLowerName.getOrDefault(columnName.toLowerCase(Locale.ROOT), FilesColumnKindEnum.STRING));
        return FileTableEntity.fromPrimitives(Primitives.of(
            FilesKeyEnum.FILE_FORMAT, savedTable.get(FilesKeyEnum.FILE_FORMAT),
            FilesKeyEnum.SHEET_NAME, getUntrimmedString(savedTable.get(FilesKeyEnum.SHEET_NAME)),
            FilesKeyEnum.CSV_DELIMITER, getSavedDelimiter(savedTable),
            FilesKeyEnum.LINE_SEPARATOR, String.valueOf(savedTable.get(FilesKeyEnum.LINE_SEPARATOR)),
            FilesKeyEnum.HAS_BOM, savedTable.get(FilesKeyEnum.HAS_BOM),
            FilesKeyEnum.COLUMN_NAMES, dataColumnNames,
            FilesKeyEnum.COLUMN_KINDS, columnKinds,
            FilesKeyEnum.EXPLICIT_NULL_COLUMNS, fileTableStateBuilder.getList(savedTable.get(FilesKeyEnum.EXPLICIT_NULL_COLUMNS)),
            FilesKeyEnum.ROWS, dataRows
        ));
    }

    /**
     * El separador tal cual se guardo, sin trim: es un dato donde el blanco importa (el de un TSV es "\t"). Sin
     * separador guardado (JSON), el de los ficheros nuevos.
     */
    private String getSavedDelimiter(Map<String, Object> savedTable) {
        Object csvDelimiter = savedTable.get(FilesKeyEnum.CSV_DELIMITER);
        return csvDelimiter instanceof String delimiter && !delimiter.isEmpty() ? delimiter : NEW_FILE_DELIMITER;
    }

    /**
     * Una tabla creada con SQL: CSV con comas y \n; si empieza por la columna clave de las cargadas, sin ella.
     */
    private FileTableEntity getNewCsvTable(WorkingTablesReaderJdbcRepository workingTablesReaderJdbcRepository, String tableName) throws SQLException {
        List<List<Object>> dataRows = workingTablesReaderJdbcRepository.getDataRows(tableName);
        List<String> dataColumnNames = workingTablesReaderJdbcRepository.getDataColumnNames(tableName);
        List<String> columnKinds = new ArrayList<>();
        for (int i = 0; i < dataColumnNames.size(); i++) columnKinds.add(FilesColumnKindEnum.STRING);
        return FileTableEntity.fromPrimitives(Primitives.of(
            FilesKeyEnum.FILE_FORMAT, FilesFormatEnum.CSV,
            FilesKeyEnum.CSV_DELIMITER, NEW_FILE_DELIMITER,
            FilesKeyEnum.LINE_SEPARATOR, FilesConfigEnum.LINE_SEPARATOR_LF,
            FilesKeyEnum.HAS_BOM, false,
            FilesKeyEnum.COLUMN_NAMES, dataColumnNames,
            FilesKeyEnum.COLUMN_KINDS, columnKinds,
            FilesKeyEnum.EXPLICIT_NULL_COLUMNS, List.of(),
            FilesKeyEnum.ROWS, dataRows
        ));
    }

    /**
     * El fichero en su formato y lo que se sabe de el, con la nueva huella: hasta que vuelva a cambiar, no se reescribe.
     * En una hoja de calculo, las otras hojas del libro toman la nueva fecha y tamano del fichero: no han cambiado y no
     * se recargan por ello.
     * @throws IOException si no se puede escribir
     */
    private void writeTable(String connectionUuid, String folder, String tableName, String fileName, FileTableEntity fileTableEntity, String savedAt) throws IOException {
        if (FilesFormatEnum.SPREADSHEET_FORMATS.contains(fileTableEntity.getFormat())) filesWriterDiskRepository.writeSheet(folder, fileName, fileTableEntity);
        else filesWriterDiskRepository.writeText(folder, fileName, getText(fileTableEntity));
        String rowsDigest = tableRowsDigester.getDigest(fileTableEntity.getColumnNames(), fileTableEntity.getRows());
        Map<String, Object> fileState = filesReaderDiskRepository.getFileState(folder, fileName);
        fileTablesWriterSqliteRepository.saveFileTable(fileTableStateBuilder.getFileTableState(
            connectionUuid, tableName, fileName, fileTableEntity, fileState, rowsDigest, savedAt
        ));
        fileTablesWriterSqliteRepository.updateFileState(connectionUuid, fileName, fileState.get(FilesKeyEnum.FILE_MTIME), fileState.get(FilesKeyEnum.FILE_SIZE));
    }

    private String getText(FileTableEntity fileTableEntity) {
        if (!FilesFormatEnum.JSON_FORMATS.contains(fileTableEntity.getFormat())) return csvTableWriter.getText(fileTableEntity);
        String body = jsonTableConverter.getText(
            FilesFormatEnum.JSON_ARRAY.equals(fileTableEntity.getFormat()),
            jsonTableBuilder.getDocuments(fileTableEntity),
            jsonTableBuilder.getJsonColumns(fileTableEntity),
            fileTableEntity.getLineSeparator()
        );
        return fileTableEntity.hasBom() ? FilesConfigEnum.UTF8_BOM + body : body;
    }

    /**
     * @throws FilesException
     */
    private void failIfWrongInput() {
        if (saveFilesFolderDto.getConnectionUuid().isEmpty()) {
            throw FilesException.badRequestCustom(__(FilesMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (saveFilesFolderDto.getSessionKey().isEmpty()) {
            throw FilesException.badRequestCustom(__(FilesMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
