package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.application.listtablecolumns.ListTableColumnsDto;
import modules.explorer.application.listtablecolumns.ListTableColumnsService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolHeaderEnum;

/**
 * describe_table: las columnas de una tabla, con ListTableColumnsResultDto.getColumns() y las claves de
 * {@link ExplorerKeyEnum} COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_KEY y EXTRA.
 */
public final class DescribeAiTableService extends AbstractAiSqlToolService {

    private DescribeAiTableService() {
    }

    public static DescribeAiTableService getInstance() {
        return new DescribeAiTableService();
    }

    @Override
    protected RunAiToolResultDto getSqlToolResultDto() throws SQLException {
        String tableName = getArgument(AiChatKeyEnum.TABLE);
        List<Map<String, Object>> columns = ListTableColumnsService.getInstance().invoke(ListTableColumnsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey,
            AiChatKeyEnum.DATABASE_NAME, databaseName,
            AiChatKeyEnum.TABLE_NAME, tableName
        ))).getColumns();

        List<List<String>> columnRows = new ArrayList<>();
        for (Map<String, Object> column : columns) {
            columnRows.add(getCells(
                column.get(ExplorerKeyEnum.COLUMN_NAME),
                column.get(ExplorerKeyEnum.COLUMN_TYPE),
                column.get(ExplorerKeyEnum.IS_NULLABLE),
                column.get(ExplorerKeyEnum.COLUMN_KEY),
                column.get(ExplorerKeyEnum.EXTRA)
            ));
        }
        String columnsText = aiToolResultFormatter.getTableAsText(
            List.of(AiToolHeaderEnum.NAME, AiToolHeaderEnum.TYPE, AiToolHeaderEnum.NULLABLE, AiToolHeaderEnum.KEY, AiToolHeaderEnum.EXTRA),
            columnRows
        );
        return getOkResultDto(
            columnsText, connectionName,
            __(AiChatMessageEnum.SUMMARY_COLUMNS_OF_X, databaseName + AiChatConfigEnum.QUALIFIED_NAME_SEPARATOR + tableName)
        );
    }
}
