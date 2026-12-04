package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsResultDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsService;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolHeaderEnum;

/**
 * list_tables: las tablas y vistas de una BD, con ListDatabaseObjectsResultDto.getTables() y getViews().
 */
public final class ListAiTablesService extends AbstractAiSqlToolService {

    private ListAiTablesService() {
    }

    public static ListAiTablesService getInstance() {
        return new ListAiTablesService();
    }

    @Override
    protected RunAiToolResultDto getSqlToolResultDto() throws SQLException {
        ListDatabaseObjectsResultDto listDatabaseObjectsResultDto = ListDatabaseObjectsService.getInstance().invoke(ListDatabaseObjectsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey,
            AiChatKeyEnum.DATABASE_NAME, databaseName
        )));

        List<List<String>> tableRows = new ArrayList<>();
        for (String tableName : listDatabaseObjectsResultDto.getTables()) {
            tableRows.add(getCells(tableName, AiToolHeaderEnum.KIND_TABLE));
        }
        for (String viewName : listDatabaseObjectsResultDto.getViews()) {
            tableRows.add(getCells(viewName, AiToolHeaderEnum.KIND_VIEW));
        }
        String tablesText = aiToolResultFormatter.getTableAsText(List.of(AiToolHeaderEnum.NAME, AiToolHeaderEnum.TYPE), tableRows);
        return getOkResultDto(tablesText, connectionName, __(AiChatMessageEnum.SUMMARY_TABLES_OF_X, databaseName));
    }
}
