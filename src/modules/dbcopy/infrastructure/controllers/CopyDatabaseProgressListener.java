package modules.dbcopy.infrastructure.controllers;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.control.ProgressBar;

import static core.config.Global.__;

import modules.dbcopy.infrastructure.components.DbCopyProgressListener;
import modules.dbcopy.infrastructure.views.DbCopyObjectTypeView;

/**
 * El progreso de la copia (CopyDatabaseDialogController), pasado al hilo de JavaFX: la barra avanza por objetos y,
 * dentro de una tabla, por filas (sobre la estimacion del servidor). Parar lo pide el dialogo.
 */
final class CopyDatabaseProgressListener implements DbCopyProgressListener {

    private final ProgressBar progressBar;
    private final Consumer<String> onStatus;
    private final BooleanSupplier isCancelRequested;
    private int objectIndex;
    private int objectCount;
    private String objectLabel = "";

    CopyDatabaseProgressListener(ProgressBar progressBar, Consumer<String> onStatus, BooleanSupplier isCancelRequested) {
        this.progressBar = progressBar;
        this.onStatus = onStatus;
        this.isCancelRequested = isCancelRequested;
    }

    @Override
    public void onObjectStarted(String objectType, String objectName, int objectIndex, int objectCount) {
        this.objectIndex = objectIndex;
        this.objectCount = objectCount;
        this.objectLabel = DbCopyObjectTypeView.getInstance().getTypeName(objectType) + " " + objectName;
        String status = objectIndex + "/" + objectCount + "  " + objectLabel;
        double progress = (objectIndex - 1) / (double) objectCount;
        Platform.runLater(() -> {
            progressBar.setProgress(progress);
            onStatus.accept(status);
        });
    }

    @Override
    public void onRowsCopied(String tableName, long copiedRows, long estimatedRows) {
        double tableShare = estimatedRows > 0 ? Math.min(1, copiedRows / (double) estimatedRows) : 0;
        double progress = (objectIndex - 1 + tableShare) / Math.max(1, objectCount);
        String status = objectIndex + "/" + objectCount + "  " + objectLabel + "  "
            + __("{0} filas", String.format("%,d", copiedRows) + (estimatedRows > 0 ? String.format(" / ~%,d", estimatedRows) : ""));
        Platform.runLater(() -> {
            progressBar.setProgress(progress);
            onStatus.accept(status);
        });
    }

    @Override
    public boolean isCancelled() {
        return isCancelRequested.getAsBoolean();
    }
}
