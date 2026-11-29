package modules.query.application.gettabledata;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getBool;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.domain.exceptions.ConnectionsException;

import modules.history.application.recordqueryhistory.RecordQueryHistoryDto;
import modules.history.application.recordqueryhistory.RecordQueryHistoryService;

import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.domain.enums.QueryMessageEnum;
import modules.query.domain.services.TableDataQueryBuilder;
import modules.query.domain.services.TableEditabilityChecker;
import modules.query.infrastructure.components.RunningStatementsComponent;
import modules.query.infrastructure.factories.QueryRepositoryFactory;
import modules.query.infrastructure.repositories.QueryExecutorJdbcRepository;
import modules.query.domain.exceptions.QueryException;

/**
 * La pestaña Datos de una tabla o vista (feature 7, F11 en SQLyog): lee las columnas de la tabla, monta el SELECT *
 * con el filtro, el orden (sin ORDER BY, por la clave primaria: TableDataQueryBuilder) y el limite, lo lanza en la
 * sesion de la pestaña y dice si la rejilla se puede editar (TableEditabilityChecker). El SELECT va al historial
 * (feature 8), tambien si falla. Hace red: la UI lo llama fuera del hilo de JavaFX.
 */
public final class GetTableDataService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final QueryRepositoryFactory queryRepositoryFactory;
    private final RunningStatementsComponent runningStatementsComponent;
    private final RecordQueryHistoryService recordQueryHistoryService;
    private final TableEditabilityChecker tableEditabilityChecker;
    private GetTableDataDto getTableDataDto;

    private GetTableDataService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.queryRepositoryFactory = QueryRepositoryFactory.getInstance();
        this.runningStatementsComponent = RunningStatementsComponent.getInstance();
        this.recordQueryHistoryService = RecordQueryHistoryService.getInstance();
        this.tableEditabilityChecker = TableEditabilityChecker.getInstance();
    }

    public static GetTableDataService getInstance() {
        return new GetTableDataService();
    }

    /**
     * @throws QueryException
     * @throws ConnectionsException
     * @throws SQLException si no se pueden leer las columnas o el SELECT falla: sube tal cual hasta el controller
     */
    public GetTableDataResultDto invoke(GetTableDataDto getTableDataDto) throws SQLException {
        this.getTableDataDto = getTableDataDto;
        failIfWrongInput();
        String connectionUuid = getTableDataDto.getConnectionUuid();
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(connectionUuid);
        if (connectionEntity == null) {
            throw ConnectionsException.notFoundCustom(__(ConnectionsMessageEnum.CONNECTION_X_NOT_FOUND, connectionUuid));
        }

        String sessionKey = getTableDataDto.getSessionKey();
        String databaseName = getTableDataDto.getDatabaseName();
        String tableName = getTableDataDto.getTableName();
        // las columnas antes que las filas: sin ORDER BY se ordena por la clave primaria
        List<Map<String, Object>> tableColumns = explorerReaderRepositoryFactory.getRepository(connectionUuid, sessionKey)
            .getTableColumns(databaseName, tableName);
        String selectSql = TableDataQueryBuilder.getInstance(connectionEntity.getDbEngine()).getSelectSqlOrderedByKey(
            databaseName, tableName, getTableDataDto.getWhereFilter(), getTableDataDto.getOrderBy(), getTableDataDto.getLimit(),
            tableEditabilityChecker.getPrimaryKeyColumns(tableColumns)
        );

        Map<String, Object> result = executeSelect(selectSql);
        @SuppressWarnings("unchecked")
        List<String> columnNames = result.get(QueryKeyEnum.COLUMN_NAMES) instanceof List<?> list ? (List<String>) list : List.of();
        return GetTableDataResultDto.fromPrimitives(Primitives.of(
            "selectSql", selectSql,
            "hasResultSet", getBool(result.get(QueryKeyEnum.HAS_RESULT_SET)),
            "columnNames", columnNames,
            "rows", result.getOrDefault(QueryKeyEnum.ROWS, List.of()),
            "isTruncated", getBool(result.get(QueryKeyEnum.IS_TRUNCATED)),
            "elapsedMs", result.getOrDefault(QueryKeyEnum.ELAPSED_MS, 0L),
            "editability", tableEditabilityChecker.getTableEditability(columnNames, tableColumns).toPrimitives()
        ));
    }

    /**
     * El primer resultado del SELECT (vacio si no hubo ninguno: cancelado antes de lanzarse). La fila de historial va
     * en el finally: si el SELECT falla tambien se apunta, con error.
     * @throws SQLException
     */
    private Map<String, Object> executeSelect(String selectSql) throws SQLException {
        String sessionKey = getTableDataDto.getSessionKey();
        runningStatementsComponent.startRun(sessionKey);
        long startNanos = System.nanoTime();
        int rowsCount = 0;
        boolean hasError = true;
        try {
            QueryExecutorJdbcRepository queryExecutorJdbcRepository = queryRepositoryFactory.getQueryExecutorRepository(
                getTableDataDto.getConnectionUuid(), sessionKey
            );
            useDatabaseIfChanged(queryExecutorJdbcRepository);
            List<Map<String, Object>> results = queryExecutorJdbcRepository.executeStatement(selectSql, getTableDataDto.getLimit(), sessionKey);
            Map<String, Object> result = results.isEmpty() ? Map.of() : results.getFirst();
            if (result.get(QueryKeyEnum.ROWS) instanceof List<?> rows) rowsCount = rows.size();
            hasError = false;
            return result;
        }
        finally {
            recordQueryHistoryService.invoke(RecordQueryHistoryDto.fromPrimitives(Primitives.of(
                "connectionUuid", getTableDataDto.getConnectionUuid(),
                "databaseName", getTableDataDto.getDatabaseName(),
                "sqlQuery", selectSql,
                "elapsedMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos),
                "rowsCount", rowsCount,
                "hasError", hasError
            )));
        }
    }

    /**
     * @throws SQLException
     */
    private void useDatabaseIfChanged(QueryExecutorJdbcRepository queryExecutorJdbcRepository) throws SQLException {
        String databaseName = getTableDataDto.getDatabaseName();
        if (databaseName.equals(queryExecutorJdbcRepository.getCurrentDatabase())) return;
        queryExecutorJdbcRepository.useDatabase(databaseName);
    }

    /**
     * @throws QueryException
     */
    private void failIfWrongInput() {
        if (getTableDataDto.getConnectionUuid().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (getTableDataDto.getSessionKey().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (getTableDataDto.getDatabaseName().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (getTableDataDto.getTableName().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
        if (getTableDataDto.getLimit() < 0) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "limit"));
        }
    }
}
