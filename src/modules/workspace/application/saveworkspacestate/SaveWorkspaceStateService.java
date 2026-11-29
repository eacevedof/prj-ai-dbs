package modules.workspace.application.saveworkspacestate;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;

import static core.config.Global.__;

import modules.workspace.domain.enums.WorkspaceConfigEnum;
import modules.workspace.domain.enums.WorkspaceKeyEnum;
import modules.workspace.domain.enums.WorkspaceMessageEnum;
import modules.workspace.infrastructure.repositories.WorkspaceStateWriterSqliteRepository;
import modules.workspace.domain.exceptions.WorkspaceException;

/**
 * Guarda un dato del espacio de trabajo (un filtro del panel, la BD activa de una conexion) para el siguiente arranque:
 * solo las claves de WorkspaceKeyEnum.
 */
public final class SaveWorkspaceStateService {

    private final WorkspaceStateWriterSqliteRepository workspaceStateWriterSqliteRepository;
    private final DateTimer dateTimer;
    private SaveWorkspaceStateDto saveWorkspaceStateDto;

    private SaveWorkspaceStateService() {
        this.workspaceStateWriterSqliteRepository = WorkspaceStateWriterSqliteRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static SaveWorkspaceStateService getInstance() {
        return new SaveWorkspaceStateService();
    }

    /**
     * @throws WorkspaceException
     */
    public SaveWorkspaceStateResultDto invoke(SaveWorkspaceStateDto saveWorkspaceStateDto) {
        this.saveWorkspaceStateDto = saveWorkspaceStateDto;
        failIfWrongInput();

        workspaceStateWriterSqliteRepository.upsertState(
            saveWorkspaceStateDto.getStateKey(), saveWorkspaceStateDto.getStateValue(), dateTimer.getNowDt()
        );
        return SaveWorkspaceStateResultDto.fromPrimitives(Primitives.of());
    }

    /**
     * @throws WorkspaceException
     */
    private void failIfWrongInput() {
        String stateKey = saveWorkspaceStateDto.getStateKey();
        if (!WorkspaceKeyEnum.isStateKey(stateKey)) {
            throw WorkspaceException.badRequestCustom(__(WorkspaceMessageEnum.UNKNOWN_WORKSPACE_STATE_X, stateKey));
        }
        if (saveWorkspaceStateDto.getStateValue().length() > WorkspaceConfigEnum.MAX_STATE_VALUE_LENGTH) {
            throw WorkspaceException.badRequestCustom(__(WorkspaceMessageEnum.FIELD_X_IS_TOO_LONG, stateKey));
        }
    }
}
