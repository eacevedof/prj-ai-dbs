package modules.workspace.infrastructure.controllers;

import java.io.File;

import modules.shared.domain.Primitives;

import core.boot.ErrorLogComponent;
import static core.config.Global.__;

import modules.workspace.domain.enums.WorkspaceMessageEnum;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateDto;
import modules.workspace.application.saveworkspacestate.SaveWorkspaceStateDto;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateService;
import modules.workspace.application.saveworkspacestate.SaveWorkspaceStateService;

/**
 * El ultimo fichero de un dialogo (el .sql de "Ejecutar fichero SQL"), guardado en app_workspace_state con su ruta
 * entera para que siga ahi tras reiniciar. Si no se puede leer o guardar, se apunta en errors.log y el dialogo sigue vacio.
 * <p>
 * Ayudante de los controllers de dialogo, no un componente: llama a los servicios de workspace y es la frontera que
 * decide el mejor esfuerzo (captura y apunta el fallo).
 */
public final class LastFileController {

    private final String stateKey;

    private LastFileController(String stateKey) {
        this.stateKey = stateKey;
    }

    /**
     * stateKey: una de las WorkspaceKeyEnum.*_LAST_FILE.
     */
    public static LastFileController getInstance(String stateKey) {
        return new LastFileController(stateKey);
    }

    /**
     * El guardado si aun existe; null si no hay o ya no esta.
     */
    public File getFile() {
        try {
            String savedPath = GetWorkspaceStateService.getInstance().invoke(GetWorkspaceStateDto.fromPrimitives(Primitives.of(
                "stateKey", stateKey
            ))).getStateValue().trim();
            if (!savedPath.isEmpty() && new File(savedPath).isFile()) return new File(savedPath);
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_READ_SAVED_FILE_X_X, stateKey, e.getMessage()));
        }
        return null;
    }

    public void saveFile(File file) {
        if (file == null) return;
        try {
            SaveWorkspaceStateService.getInstance().invoke(SaveWorkspaceStateDto.fromPrimitives(Primitives.of(
                "stateKey", stateKey,
                "stateValue", file.getAbsolutePath()
            )));
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_SAVE_FILE_X_X, stateKey, e.getMessage()));
        }
    }
}
