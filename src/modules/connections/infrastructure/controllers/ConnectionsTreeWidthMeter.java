package modules.connections.infrastructure.controllers;

import javafx.geometry.Insets;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * El ancho que necesita el panel de conexiones (ConnectionsPanelController) para ver entera la fila desplegada mas
 * larga, tambien las que no caben en pantalla: cada fila se mide con una celda igual a las del arbol (sangria, flecha,
 * icono y texto) fuera de la vista, como hace el propio TreeView para el ancho de su contenido. Mas el margen de la
 * barra de desplazamiento y los bordes.
 */
final class ConnectionsTreeWidthMeter {

    // lo que se suma al texto mas largo del arbol al ajustar el panel: la barra de desplazamiento vertical y un respiro
    private static final double TREE_SCROLLBAR_MARGIN = 20;

    private final ConnectionsPanelController panel;

    ConnectionsTreeWidthMeter(ConnectionsPanelController panel) {
        this.panel = panel;
    }

    double getTreeContentWidth() {
        TreeView<Object> connectionsTreeView = panel.connectionsTreeView;
        if (connectionsTreeView.getScene() == null) return 0;
        TreeCell<Object> measuringCell = new ConnectionsTreeCell(panel);
        StackPane disclosureArrow = new StackPane();
        disclosureArrow.getStyleClass().add("arrow");
        StackPane disclosureNode = new StackPane(disclosureArrow);
        disclosureNode.getStyleClass().add("tree-disclosure-node");
        measuringCell.setDisclosureNode(disclosureNode);
        measuringCell.setManaged(false);
        measuringCell.setVisible(false);
        measuringCell.updateTreeView(connectionsTreeView);
        VBox panelRoot = (VBox) connectionsTreeView.getParent();
        panelRoot.getChildren().add(measuringCell);
        double maxRowWidth = 0;
        try {
            for (int rowIndex = 0; rowIndex < connectionsTreeView.getExpandedItemCount(); rowIndex++) {
                measuringCell.updateIndex(rowIndex);
                measuringCell.applyCss();
                maxRowWidth = Math.max(maxRowWidth, measuringCell.prefWidth(-1));
            }
        }
        finally {
            measuringCell.updateIndex(-1);
            panelRoot.getChildren().remove(measuringCell);
        }
        Insets treeInsets = connectionsTreeView.getInsets();
        Insets panelInsets = panelRoot.getInsets();
        return maxRowWidth + treeInsets.getLeft() + treeInsets.getRight() + panelInsets.getLeft() + panelInsets.getRight()
            + TREE_SCROLLBAR_MARGIN;
    }
}
