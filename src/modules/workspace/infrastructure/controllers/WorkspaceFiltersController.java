package modules.workspace.infrastructure.controllers;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.util.Duration;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;

import core.boot.ErrorLogComponent;
import static core.config.Global.__;

import modules.connections.infrastructure.controllers.ConnectionsPanelController;

import modules.workspace.domain.enums.WorkspaceKeyEnum;
import modules.workspace.domain.enums.WorkspaceMessageEnum;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateDto;
import modules.workspace.application.saveworkspacestate.SaveWorkspaceStateDto;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateService;
import modules.workspace.application.saveworkspacestate.SaveWorkspaceStateService;

/**
 * Los filtros del panel de conexiones entre arranques (MainWindowController): se leen al abrir la ventana y se guardan
 * un poco despues de dejar de escribir. Un fallo va a errors.log: se guardan solos, sin dialogo.
 */
final class WorkspaceFiltersController extends AbstractFxController {

    // los filtros se guardan un poco despues de dejar de escribir
    private static final double SAVE_FILTERS_DELAY_MS = 600;

    private final ConnectionsPanelController connectionsPanelController;
    private final PauseTransition saveFiltersDelay = new PauseTransition(Duration.millis(SAVE_FILTERS_DELAY_MS));
    private String pendingDatabaseFilter = "";
    private String pendingObjectFilter = "";

    WorkspaceFiltersController(ConnectionsPanelController connectionsPanelController) {
        this.connectionsPanelController = connectionsPanelController;
    }

    /**
     * Los filtros guardados al panel y, desde ahi, cada cambio se guarda con retardo.
     */
    void install() {
        restoreFilters();
        saveFiltersDelay.setOnFinished(event -> saveFilters());
        connectionsPanelController.setOnFiltersChanged((databaseFilter, objectFilter) -> {
            pendingDatabaseFilter = databaseFilter;
            pendingObjectFilter = objectFilter;
            saveFiltersDelay.playFromStart();
        });
    }

    /**
     * Al salir de la app: los que esten por guardar.
     */
    void saveIfPending() {
        if (saveFiltersDelay.getStatus() == Animation.Status.RUNNING) saveFilters();
    }

    /**
     * Restablecer el espacio de trabajo: filtros vacios sin volver a guardarlos (quedan como el primer dia, sin fila).
     */
    void clear() {
        connectionsPanelController.setFilters("", "");
        saveFiltersDelay.stop();
        pendingDatabaseFilter = "";
        pendingObjectFilter = "";
    }

    /**
     * Los filtros del panel tal como se dejaron en el ultimo arranque.
     */
    private void restoreFilters() {
        try {
            connectionsPanelController.setFilters(getSavedState(WorkspaceKeyEnum.DATABASE_FILTER), getSavedState(WorkspaceKeyEnum.OBJECT_FILTER));
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_READ_FILTERS_X, getErrorMessage(e)));
        }
    }

    private String getSavedState(String stateKey) {
        return GetWorkspaceStateService.getInstance().invoke(GetWorkspaceStateDto.fromPrimitives(Primitives.of(
            "stateKey", stateKey
        ))).getStateValue();
    }

    private void saveFilters() {
        saveFiltersDelay.stop();
        try {
            saveState(WorkspaceKeyEnum.DATABASE_FILTER, pendingDatabaseFilter);
            saveState(WorkspaceKeyEnum.OBJECT_FILTER, pendingObjectFilter);
        }
        catch (RuntimeException e) {
            // se guarda solo, al escribir: un fallo no debe sacar un dialogo
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_SAVE_FILTERS_X, getErrorMessage(e)));
        }
    }

    private void saveState(String stateKey, String stateValue) {
        SaveWorkspaceStateService.getInstance().invoke(SaveWorkspaceStateDto.fromPrimitives(Primitives.of(
            "stateKey", stateKey,
            "stateValue", stateValue
        )));
    }
}
