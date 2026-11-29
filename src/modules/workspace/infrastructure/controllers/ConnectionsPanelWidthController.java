package modules.workspace.infrastructure.controllers;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.SplitPane;
import javafx.scene.input.MouseEvent;

import modules.connections.infrastructure.controllers.ConnectionsPanelController;

/**
 * El ancho del panel de conexiones en la ventana (MainWindowController): mide lo justo para leer la fila mas larga del
 * arbol (al arrancar y cada vez que se abre, pliega o filtra algo), hasta que el usuario arrastra el divisor: desde ahi
 * manda su ancho. Al cambiar el tamaño de la ventana el panel conserva su ancho en pixeles y crece o encoge el lado
 * derecho.
 */
final class ConnectionsPanelWidthController {

    // el ajuste automatico del panel de conexiones no pasa de media ventana
    private static final double MAX_PANEL_FRACTION = 0.5;
    // la clase CSS del divisor de un SplitPane de JavaFX
    private static final String STYLE_SPLIT_PANE_DIVIDER = "split-pane-divider";

    private final SplitPane mainSplitPane;
    private final ConnectionsPanelController connectionsPanelController;
    // el panel de conexiones se ajusta solo al texto mas largo del arbol hasta que el usuario mueve el divisor a mano
    private boolean isDividerMovedByUser;

    ConnectionsPanelWidthController(SplitPane mainSplitPane, ConnectionsPanelController connectionsPanelController) {
        this.mainSplitPane = mainSplitPane;
        this.connectionsPanelController = connectionsPanelController;
    }

    void install() {
        SplitPane.setResizableWithParent(mainSplitPane.getItems().getFirst(), false);
        connectionsPanelController.setOnTreeContentWidthChanged(this::fitPanelWidth);
        mainSplitPane.widthProperty().addListener((observable, oldWidth, newWidth) -> {
            if (oldWidth.doubleValue() > 0 || newWidth.doubleValue() <= 0) return;
            Platform.runLater(() -> fitPanelWidth(connectionsPanelController.getTreeContentWidth()));
        });
        mainSplitPane.addEventFilter(MouseEvent.MOUSE_PRESSED, mouseEvent -> {
            if (isOnDivider(mouseEvent.getTarget())) isDividerMovedByUser = true;
        });
    }

    private void fitPanelWidth(double panelWidth) {
        double splitPaneWidth = mainSplitPane.getWidth();
        if (isDividerMovedByUser || panelWidth <= 0 || splitPaneWidth <= 0) return;
        mainSplitPane.setDividerPositions(Math.min(panelWidth / splitPaneWidth, MAX_PANEL_FRACTION));
    }

    private boolean isOnDivider(Object eventTarget) {
        Node node = eventTarget instanceof Node targetNode ? targetNode : null;
        while (node != null && node != mainSplitPane) {
            if (node.getStyleClass().contains(STYLE_SPLIT_PANE_DIVIDER)) return true;
            node = node.getParent();
        }
        return false;
    }
}
