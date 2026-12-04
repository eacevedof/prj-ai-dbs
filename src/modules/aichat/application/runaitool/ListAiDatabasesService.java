package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.listdatabases.ListDatabasesService;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolHeaderEnum;

/**
 * list_databases: las BD de una conexion, con ListDatabasesResultDto.getDatabaseNames().
 */
public final class ListAiDatabasesService extends AbstractAiSqlToolService {

    private ListAiDatabasesService() {
    }

    public static ListAiDatabasesService getInstance() {
        return new ListAiDatabasesService();
    }

    @Override
    protected RunAiToolResultDto getSqlToolResultDto() throws SQLException {
        List<String> listedDatabaseNames = ListDatabasesService.getInstance().invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey
        ))).getDatabaseNames();

        List<List<String>> databaseRows = new ArrayList<>();
        for (String listedDatabaseName : listedDatabaseNames) {
            databaseRows.add(getCells(listedDatabaseName));
        }
        String databasesText = aiToolResultFormatter.getTableAsText(List.of(AiToolHeaderEnum.DATABASE), databaseRows);
        return getOkResultDto(databasesText, connectionName, __(AiChatMessageEnum.SUMMARY_DATABASES_OF_X, connectionName));
    }
}
