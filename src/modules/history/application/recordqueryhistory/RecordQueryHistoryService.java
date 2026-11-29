package modules.history.application.recordqueryhistory;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.domain.enums.QueryHistoryConfigEnum;
import modules.history.domain.enums.QueryHistoryKeyEnum;
import modules.history.infrastructure.repositories.QueryHistoryWriterSqliteRepository;

/**
 * Feature 8: apunta en el historial lo que se lanzo contra una BD destino, lecturas y escrituras (SQL del editor,
 * cambios de la rejilla, ALTER, DROP, copia y renombrado de BD, ficheros SQL), tambien si fallo. Se queda con las
 * ultimas MAX_HISTORY_ROWS. Si la BD local falla al apuntarlo, la operacion no se pierde por eso: el historial es
 * secundario y esta fila se pierde (excepcion declarada a "los servicios no capturan", como el aviso por correo).
 */
public final class RecordQueryHistoryService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final QueryHistoryWriterSqliteRepository queryHistoryWriterSqliteRepository;
    private final DateTimer dateTimer;
    private RecordQueryHistoryDto recordQueryHistoryDto;

    private RecordQueryHistoryService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.queryHistoryWriterSqliteRepository = QueryHistoryWriterSqliteRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static RecordQueryHistoryService getInstance() {
        return new RecordQueryHistoryService();
    }

    public RecordQueryHistoryResultDto invoke(RecordQueryHistoryDto recordQueryHistoryDto) {
        this.recordQueryHistoryDto = recordQueryHistoryDto;
        try {
            ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(recordQueryHistoryDto.getConnectionUuid());
            queryHistoryWriterSqliteRepository.insertHistory(Primitives.of(
                QueryHistoryKeyEnum.CONNECTION_UUID, recordQueryHistoryDto.getConnectionUuid(),
                QueryHistoryKeyEnum.CONNECTION_NAME, connectionEntity == null ? "" : connectionEntity.getConnectionName(),
                QueryHistoryKeyEnum.DATABASE_NAME, recordQueryHistoryDto.getDatabaseName(),
                QueryHistoryKeyEnum.SQL_QUERY, recordQueryHistoryDto.getSqlQuery(),
                QueryHistoryKeyEnum.EXECUTED_AT, dateTimer.getNowDt(),
                QueryHistoryKeyEnum.ELAPSED_MS, recordQueryHistoryDto.getElapsedMs(),
                QueryHistoryKeyEnum.ROWS_COUNT, recordQueryHistoryDto.getRowsCount(),
                QueryHistoryKeyEnum.HAS_ERROR, recordQueryHistoryDto.hasError()
            ));
            queryHistoryWriterSqliteRepository.deleteOlderThanLast(QueryHistoryConfigEnum.MAX_HISTORY_ROWS);
        }
        catch (RuntimeException e) {
            // el historial no bloquea la operacion: se pierde esta fila. Cualquier fallo, no solo el de SQLite: se llama
            // desde finally y una excepcion aqui taparia el error original de la operacion
        }
        return RecordQueryHistoryResultDto.fromPrimitives(Primitives.of());
    }
}
