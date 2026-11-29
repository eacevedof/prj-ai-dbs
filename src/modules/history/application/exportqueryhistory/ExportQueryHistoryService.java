package modules.history.application.exportqueryhistory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;

import static core.config.Global.__;

import modules.history.domain.enums.QueryHistoryConfigEnum;
import modules.history.domain.enums.QueryHistoryMessageEnum;
import modules.history.domain.services.QueryHistorySqlScriptBuilder;
import modules.history.infrastructure.repositories.QueryHistoryReaderSqliteRepository;
import modules.history.infrastructure.repositories.QueryHistoryWriterFileRepository;
import modules.history.domain.exceptions.QueryHistoryException;

/**
 * Exporta a un .sql lo que filtra la pestaña Historial (una conexion o todas, y el texto buscado) en orden de ejecucion,
 * para volver a lanzarlo con Importar y llegar a la misma foto (QueryHistorySqlScriptBuilder).
 */
public final class ExportQueryHistoryService {

    private final QueryHistoryReaderSqliteRepository queryHistoryReaderSqliteRepository;
    private final QueryHistoryWriterFileRepository queryHistoryWriterFileRepository;
    private final DateTimer dateTimer;
    private ExportQueryHistoryDto exportQueryHistoryDto;

    private ExportQueryHistoryService() {
        this.queryHistoryReaderSqliteRepository = QueryHistoryReaderSqliteRepository.getInstance();
        this.queryHistoryWriterFileRepository = QueryHistoryWriterFileRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static ExportQueryHistoryService getInstance() {
        return new ExportQueryHistoryService();
    }

    /**
     * @throws QueryHistoryException
     * @throws IOException si no se puede escribir el fichero: sube tal cual hasta el controller
     */
    public ExportQueryHistoryResultDto invoke(ExportQueryHistoryDto exportQueryHistoryDto) throws IOException {
        this.exportQueryHistoryDto = exportQueryHistoryDto;
        failIfWrongInput();
        // el lector da lo mas reciente primero; el script va en orden de ejecucion
        List<Map<String, Object>> historyRows = queryHistoryReaderSqliteRepository.getHistory(
            exportQueryHistoryDto.getConnectionUuid(), exportQueryHistoryDto.getSearchText(), QueryHistoryConfigEnum.MAX_HISTORY_ROWS
        ).reversed();
        String script = QueryHistorySqlScriptBuilder.getInstance(exportQueryHistoryDto.getDbEngine())
            .getScript(historyRows, dateTimer.getNowDt());
        queryHistoryWriterFileRepository.writeScript(Path.of(exportQueryHistoryDto.getFilePath()), script);
        return ExportQueryHistoryResultDto.fromPrimitives(Primitives.of(
            "exportedCount", historyRows.size(),
            "filePath", exportQueryHistoryDto.getFilePath()
        ));
    }

    /**
     * @throws QueryHistoryException
     */
    private void failIfWrongInput() {
        if (exportQueryHistoryDto.getFilePath().isEmpty()) {
            throw QueryHistoryException.badRequestCustom(__(QueryHistoryMessageEnum.FIELD_IS_REQUIRED_X, "filePath"));
        }
    }
}
