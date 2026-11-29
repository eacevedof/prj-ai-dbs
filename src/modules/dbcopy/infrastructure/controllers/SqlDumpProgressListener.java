package modules.dbcopy.infrastructure.controllers;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.control.ProgressBar;

import static core.config.Global.__;

import modules.dbcopy.infrastructure.components.DbCopyProgressListener;

/**
 * El progreso del volcado SQL (SqlDumpDialogController), pasado al hilo de JavaFX: la barra avanza por objetos y,
 * dentro de una tabla, por filas (sobre la estimacion del servidor). Parar lo pide el dialogo.
 */
final class SqlDumpProgressListener implements DbCopyProgressListener {

    private final ProgressBar progressBar;
    private final Consumer<String> onStatus;
    private final BooleanSupplier isCancelRequested;
    private int objectIndex;
    private int objectCount;

    SqlDumpProgressListener(ProgressBar progressBar, Consumer<String> onStatus, BooleanSupplier isCancelRequested) {
        this.progressBar = progressBar;
        this.onStatus = onStatus;
        this.isCancelRequested = isCancelRequested;
    }

    @Override
    public void onObjectStarted(String objectType, String objectName, int objectIndex, int objectCount) {
        this.objectIndex = objectIndex;
        this.objectCount = objectCount;
        Platform.runLater(() -> {
            progressBar.setProgress(objectCount == 0 ? 0 : (objectIndex - 1) / (double) objectCount);
            onStatus.accept(__("Exportando {0} ({1}/{2})...", objectName, objectIndex, objectCount));
        });
    }

    @Override
    public void onRowsCopied(String tableName, long copiedRows, long estimatedRows) {
        Platform.runLater(() -> {
            double tableShare = estimatedRows <= 0 ? 0 : Math.min(1, copiedRows / (double) estimatedRows);
            progressBar.setProgress(objectCount == 0 ? 0 : (objectIndex - 1 + tableShare) / objectCount);
            onStatus.accept(__("Exportando {0}: {1} filas", tableName, String.format("%,d", copiedRows)));
        });
    }

    @Override
    public boolean isCancelled() {
        return isCancelRequested.getAsBoolean();
    }
}
