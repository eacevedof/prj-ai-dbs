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
 * La ultima carpeta de un dialogo de ficheros (Volcado SQL, Exportar como, Ejecutar fichero SQL), guardada en
 * app_workspace_state para que siga ahi tras reiniciar: manda la ultima que se eligio o en la que se escribio. Si no
 * se puede leer o guardar, se apunta en errors.log y el dialogo sigue con la carpeta del usuario.
 * <p>
 * Ayudante de los controllers de dialogo, no un componente: llama a los servicios de workspace y es la frontera que
 * decide el mejor esfuerzo (captura y apunta el fallo).
 */
public final class LastDirectoryController {

    private final String stateKey;

    private LastDirectoryController(String stateKey) {
        this.stateKey = stateKey;
    }

    /**
     * stateKey: una de las WorkspaceKeyEnum.*_DIRECTORY.
     */
    public static LastDirectoryController getInstance(String stateKey) {
        return new LastDirectoryController(stateKey);
    }

    /**
     * La guardada si aun existe; si no, la carpeta del usuario.
     */
    public File getDirectory() {
        try {
            String savedPath = GetWorkspaceStateService.getInstance().invoke(GetWorkspaceStateDto.fromPrimitives(Primitives.of(
                "stateKey", stateKey
            ))).getStateValue().trim();
            if (!savedPath.isEmpty() && new File(savedPath).isDirectory()) return new File(savedPath);
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_READ_SAVED_FOLDER_X_X, stateKey, e.getMessage()));
        }
        return new File(System.getProperty("user.home"));
    }

    /**
     * La carpeta del fichero (o la propia carpeta si ya lo es); nada si no hay ruta.
     */
    public void saveDirectoryOf(File file) {
        if (file == null) return;
        File directory = file.isDirectory() ? file : file.getAbsoluteFile().getParentFile();
        if (directory == null) return;
        try {
            SaveWorkspaceStateService.getInstance().invoke(SaveWorkspaceStateDto.fromPrimitives(Primitives.of(
                "stateKey", stateKey,
                "stateValue", directory.getPath()
            )));
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_SAVE_FOLDER_X_X, stateKey, e.getMessage()));
        }
    }
}
