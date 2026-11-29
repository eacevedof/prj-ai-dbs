package modules.history.application.clearqueryhistory;

import modules.shared.domain.Primitives;

import modules.history.infrastructure.repositories.QueryHistoryWriterSqliteRepository;

/**
 * Limpia el historial: el de una conexion o, sin conexion, el de todas.
 */
public final class ClearQueryHistoryService {

    private final QueryHistoryWriterSqliteRepository queryHistoryWriterSqliteRepository;
    private ClearQueryHistoryDto clearQueryHistoryDto;

    private ClearQueryHistoryService() {
        this.queryHistoryWriterSqliteRepository = QueryHistoryWriterSqliteRepository.getInstance();
    }

    public static ClearQueryHistoryService getInstance() {
        return new ClearQueryHistoryService();
    }

    public ClearQueryHistoryResultDto invoke(ClearQueryHistoryDto clearQueryHistoryDto) {
        this.clearQueryHistoryDto = clearQueryHistoryDto;
        int deletedCount = clearQueryHistoryDto.getConnectionUuid().isEmpty()
            ? queryHistoryWriterSqliteRepository.deleteAllHistory()
            : queryHistoryWriterSqliteRepository.deleteConnectionHistory(clearQueryHistoryDto.getConnectionUuid());
        return ClearQueryHistoryResultDto.fromPrimitives(Primitives.of("deletedCount", deletedCount));
    }
}
