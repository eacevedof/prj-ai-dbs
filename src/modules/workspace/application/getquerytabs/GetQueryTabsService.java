package modules.workspace.application.getquerytabs;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.workspace.domain.enums.WorkspaceKeyEnum;
import modules.workspace.domain.enums.WorkspaceMessageEnum;
import modules.workspace.infrastructure.repositories.QueryTabsReaderSqliteRepository;
import modules.workspace.infrastructure.repositories.WorkspaceStateReaderSqliteRepository;
import modules.workspace.domain.exceptions.WorkspaceException;

/**
 * Las pestañas de query guardadas de una conexion y su BD activa, para abrirla como se dejo.
 */
public final class GetQueryTabsService {

    private final WorkspaceStateReaderSqliteRepository workspaceStateReaderSqliteRepository;
    private final QueryTabsReaderSqliteRepository queryTabsReaderSqliteRepository;
    private GetQueryTabsDto getQueryTabsDto;

    private GetQueryTabsService() {
        this.workspaceStateReaderSqliteRepository = WorkspaceStateReaderSqliteRepository.getInstance();
        this.queryTabsReaderSqliteRepository = QueryTabsReaderSqliteRepository.getInstance();
    }

    public static GetQueryTabsService getInstance() {
        return new GetQueryTabsService();
    }

    /**
     * @throws WorkspaceException
     */
    public GetQueryTabsResultDto invoke(GetQueryTabsDto getQueryTabsDto) {
        this.getQueryTabsDto = getQueryTabsDto;
        failIfWrongInput();

        String connectionUuid = getQueryTabsDto.getConnectionUuid();
        String activeDatabase = workspaceStateReaderSqliteRepository.getStateValue(WorkspaceKeyEnum.ACTIVE_DATABASE_PREFIX + connectionUuid);
        return GetQueryTabsResultDto.fromPrimitives(Primitives.of(
            "activeDatabase", activeDatabase == null ? "" : activeDatabase,
            "queryTabs", queryTabsReaderSqliteRepository.getQueryTabs(connectionUuid)
        ));
    }

    /**
     * @throws WorkspaceException
     */
    private void failIfWrongInput() {
        if (getQueryTabsDto.getConnectionUuid().isEmpty()) {
            throw WorkspaceException.badRequestCustom(__(WorkspaceMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
    }
}
