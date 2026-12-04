package modules.connections.infrastructure.controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.MultipleSelectionModel;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.util.Duration;

import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.connections.domain.enums.ConnectionsKeyEnum;

/**
 * El panel de conexiones guardadas, en arbol: cada conexion con su color y, si esta abierta, su arbol de objetos
 * colgando debajo (BD, tablas, columnas), como el Object Browser de SQLyog. Abrir (doble clic o Enter) / nueva /
 * editar / clonar / borrar / refrescar, y los filtros de BD y de objetos, que valen para todas las conexiones abiertas.
 * <p>
 * Sus partes, en este paquete: ConnectionsPanelActions (leer, editar, clonar, renombrar y borrar conexiones),
 * ConnectionsPanelMenu (el menu de cada conexion) y ConnectionsTreeCell (la fila de cada conexion). El estado que leen
 * es de paquete.
 */
public final class ConnectionsPanelController extends AbstractFxController {

    // el ajuste espera a que el arbol deje de cambiar (cargar una BD trae muchas filas seguidas)
    private static final double TREE_WIDTH_DELAY_MS = 150;

    // lo leen las partes del panel (mismo paquete)
    @FXML
    TreeView<Object> connectionsTreeView;
    final TreeItem<Object> rootItem = new TreeItem<>();
    final Map<String, TreeItem<Object>> connectionItemsByUuid = new LinkedHashMap<>();
    final Set<String> openConnectionUuids = new HashSet<>();
    final ConnectionsPanelActions panelActions = new ConnectionsPanelActions(this);
    final ConnectionsPanelMenu panelMenu = new ConnectionsPanelMenu(this);
    private final ConnectionsTreeWidthMeter treeWidthMeter = new ConnectionsTreeWidthMeter(this);

    @FXML
    private TextField databaseFilterField;
    @FXML
    private TextField objectFilterField;
    @FXML
    private Button clearFiltersButton;
    @FXML
    private Label treeStatusLabel;
    @FXML
    private Button editButton;
    @FXML
    private Button cloneButton;
    @FXML
    private Button deleteButton;
    @FXML
    private Button disconnectButton;
    @FXML
    private Button refreshButton;
    @FXML
    private Button createDatabaseButton;

    private final Map<String, ConnectionTreeHandler> treeHandlersByUuid = new HashMap<>();
    private final Map<String, String> treeStatusesByUuid = new HashMap<>();
    private Consumer<Map<String, Object>> onOpenConnection = connection -> { };
    private Consumer<String> onDisconnectConnection = connectionUuid -> { };
    private BiConsumer<String, String> onFiltersChanged = (databaseFilter, objectFilter) -> { };
    private Consumer<String> onConnectionFocused = connectionUuid -> { };
    private DoubleConsumer onTreeContentWidthChanged = contentWidth -> { };
    private final PauseTransition treeContentWidthDelay = new PauseTransition(Duration.millis(TREE_WIDTH_DELAY_MS));

    @FXML
    private void initialize() {
        connectionsTreeView.setRoot(rootItem);
        connectionsTreeView.setCellFactory(treeView -> new ConnectionsTreeCell(this));
        // varias filas elegidas: el arbol de cada conexion decide que hace con ellas (p. ej. borrar varias tablas)
        connectionsTreeView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        // abrir, plegar, cargar o filtrar cambia las filas que se ven: el panel se ajusta al texto mas largo, una vez
        // cuando deja de cambiar (al cargar una BD llegan muchas filas seguidas)
        treeContentWidthDelay.setOnFinished(event -> onTreeContentWidthChanged.accept(getTreeContentWidth()));
        rootItem.addEventHandler(TreeItem.treeNotificationEvent(), event -> treeContentWidthDelay.playFromStart());
        connectionsTreeView.getSelectionModel().selectedItemProperty().addListener(
            (observable, oldItem, newItem) -> onSelectionChanged(newItem)
        );
        connectionsTreeView.setOnMouseClicked(mouseEvent -> {
            if (mouseEvent.getButton() != MouseButton.PRIMARY || mouseEvent.getClickCount() != 2) return;
            TreeItem<Object> selectedItem = getSelectedItem();
            if (isConnectionItem(selectedItem)) {
                onOpenConnection();
                return;
            }
            ConnectionTreeHandler treeHandler = getTreeHandler(selectedItem);
            if (treeHandler != null) treeHandler.onActivated(selectedItem);
        });
        connectionsTreeView.setOnKeyPressed(keyEvent -> {
            TreeItem<Object> selectedItem = getSelectedItem();
            if (keyEvent.getCode() == KeyCode.ENTER && isConnectionItem(selectedItem)) {
                onOpenConnection();
                keyEvent.consume();
                return;
            }
            ConnectionTreeHandler treeHandler = getTreeHandler(selectedItem);
            if (treeHandler == null) return;
            if (isConnectionItem(selectedItem)) {
                if (keyEvent.getCode() == KeyCode.F5) {
                    treeHandler.refresh(selectedItem);
                    keyEvent.consume();
                }
                return;
            }
            treeHandler.onKeyPressed(selectedItem, keyEvent);
        });
        databaseFilterField.textProperty().addListener((observable, oldFilter, newFilter) -> applyFilters());
        objectFilterField.textProperty().addListener((observable, oldFilter, newFilter) -> applyFilters());
        clearFiltersButton.setDisable(true);
        onSelectionChanged(null);
        panelActions.loadConnections(null);
    }

    /**
     * Lo fija la ventana principal: que hacer al abrir una conexion (su pestaña; si ya esta abierta, ponerla delante).
     */
    public void setOnOpenConnection(Consumer<Map<String, Object>> onOpenConnection) {
        this.onOpenConnection = onOpenConnection;
    }

    /**
     * Lo fija la ventana principal: al elegir un nodo de una conexion abierta, su pestaña pasa delante.
     */
    public void setOnConnectionFocused(Consumer<String> onConnectionFocused) {
        this.onConnectionFocused = onConnectionFocused;
    }

    /**
     * Se llama cuando cambian las filas desplegadas del arbol, con el ancho que necesita el panel para que se lea la
     * fila mas larga (ver getTreeContentWidth).
     */
    public void setOnTreeContentWidthChanged(DoubleConsumer onTreeContentWidthChanged) {
        this.onTreeContentWidthChanged = onTreeContentWidthChanged;
    }

    /**
     * El ancho del panel para ver entera la fila desplegada mas larga, tambien las que no caben en pantalla: cada fila
     * se mide con una celda igual a las del arbol (sangria, flecha, icono y texto) fuera de la vista, como hace el
     * propio TreeView para el ancho de su contenido. Mas el margen de la barra de desplazamiento y los bordes.
     */
    public double getTreeContentWidth() {
        return treeWidthMeter.getTreeContentWidth();
    }

    /**
     * Lo fija la ventana principal: "Desconectar" cierra la pestaña de la conexion (y con ella sus sesiones).
     */
    public void setOnDisconnectConnection(Consumer<String> onDisconnectConnection) {
        this.onDisconnectConnection = onDisconnectConnection;
    }

    /**
     * Lo fija la ventana principal: guardar los filtros para el siguiente arranque.
     */
    public void setOnFiltersChanged(BiConsumer<String, String> onFiltersChanged) {
        this.onFiltersChanged = onFiltersChanged;
    }

    /**
     * Los filtros guardados, al arrancar: se aplican a los arboles como si se hubieran escrito.
     */
    public void setFilters(String databaseFilter, String objectFilter) {
        databaseFilterField.setText(databaseFilter);
        objectFilterField.setText(objectFilter);
    }

    @FXML
    private void onClearFilters() {
        setFilters("", "");
        databaseFilterField.requestFocus();
    }

    /**
     * La conexion tiene su pestaña abierta: "conectada" en el panel, se puede desconectar y no borrar. Vale para todos
     * los motores; Redis y MongoDB no cuelgan arbol, asi que no basta con attachTree.
     */
    public void markConnectionOpen(String connectionUuid) {
        openConnectionUuids.add(connectionUuid);
        TreeItem<Object> connectionItem = connectionItemsByUuid.get(connectionUuid);
        if (connectionItem != null) selectOnly(connectionItem);
        connectionsTreeView.refresh();
        onSelectionChanged(getSelectedItem());
    }

    /**
     * Cuelga el arbol de objetos de una conexion abierta bajo su nodo.
     */
    public void attachTree(String connectionUuid, ConnectionTreeHandler treeHandler) {
        TreeItem<Object> connectionItem = connectionItemsByUuid.get(connectionUuid);
        if (connectionItem == null) return;
        treeHandlersByUuid.put(connectionUuid, treeHandler);
        treeHandler.setFilters(databaseFilterField.getText(), objectFilterField.getText());
        treeHandler.attach(connectionItem, connectionsTreeView::refresh, status -> setTreeStatus(connectionUuid, status));
        selectOnly(connectionItem);
        connectionsTreeView.refresh();
        onSelectionChanged(getSelectedItem());
    }

    /**
     * Al cerrar la pestaña: la conexion se queda en el panel, plegada y sin hijos.
     */
    public void detachTree(String connectionUuid) {
        openConnectionUuids.remove(connectionUuid);
        treeHandlersByUuid.remove(connectionUuid);
        treeStatusesByUuid.remove(connectionUuid);
        TreeItem<Object> connectionItem = connectionItemsByUuid.get(connectionUuid);
        if (connectionItem != null) {
            connectionItem.getChildren().clear();
            connectionItem.setExpanded(false);
        }
        connectionsTreeView.refresh();
        onSelectionChanged(getSelectedItem());
    }

    /**
     * Las opciones de la conexion (las del clic derecho de su fila: editar, clonar, renombrar, refrescar, crear BD,
     * desconectar...), para el menu de su pestaña. Cada opcion elige antes la conexion en el panel. Vacio si la conexion
     * ya no esta en el panel.
     */
    public List<MenuItem> getConnectionMenuItems(String connectionUuid) {
        TreeItem<Object> connectionItem = connectionItemsByUuid.get(connectionUuid);
        if (connectionItem == null) return List.of();
        ContextMenu contextMenu = panelMenu.getConnectionContextMenu(connectionItem, openConnectionUuids.contains(connectionUuid));
        List<MenuItem> menuItems = new ArrayList<>(contextMenu.getItems());
        contextMenu.getItems().clear();
        return menuItems;
    }

    @FXML
    void onOpenConnection() {
        Map<String, Object> connection = getSelectedConnection();
        if (connection == null) return;
        onOpenConnection.accept(connection);
    }

    @FXML
    private void onNewConnection() {
        panelActions.openConnectionDialog("");
    }

    @FXML
    void onEditConnection() {
        Map<String, Object> connection = getSelectedConnection();
        if (connection == null) return;
        panelActions.openConnectionDialog(getConnectionUuid(connection));
    }

    @FXML
    private void onCloneConnection() {
        panelActions.cloneConnection();
    }

    /**
     * Solo con la fila de la conexion elegida y su pestaña cerrada: borrar desde un nodo de dentro seria un accidente.
     */
    @FXML
    private void onDeleteConnection() {
        panelActions.deleteConnection();
    }

    /**
     * Cierra la conexion elegida: su pestaña, sus sesiones y su arbol; la conexion se queda en el panel "sin conexion".
     */
    @FXML
    void onDisconnectConnection() {
        Map<String, Object> connection = getSelectedConnection();
        if (connection == null) return;
        String connectionUuid = getConnectionUuid(connection);
        if (!openConnectionUuids.contains(connectionUuid)) return;
        selectOnly(connectionItemsByUuid.get(connectionUuid));
        onDisconnectConnection.accept(connectionUuid);
    }

    /**
     * "Crear BD" en la conexion elegida (abierta y de un motor que crea BDs): el dialogo es del arbol de la conexion.
     */
    @FXML
    void onCreateDatabase() {
        TreeItem<Object> connectionItem = getConnectionItem(getSelectedItem());
        ConnectionTreeHandler treeHandler = getTreeHandler(connectionItem);
        if (treeHandler == null || !treeHandler.canCreateDatabase()) return;
        treeHandler.createDatabase(getTrimmedString(getConnection(connectionItem).get(ConnectionsKeyEnum.CONNECTION_NAME)));
    }

    /**
     * F5 o el boton: la BD del nodo elegido, o todas las de su conexion si esta elegida la conexion.
     */
    @FXML
    void onRefresh() {
        TreeItem<Object> selectedItem = getSelectedItem();
        ConnectionTreeHandler treeHandler = getTreeHandler(selectedItem);
        if (treeHandler != null) treeHandler.refresh(selectedItem);
    }

    void onSelectionChanged(TreeItem<Object> selectedItem) {
        TreeItem<Object> connectionItem = getConnectionItem(selectedItem);
        boolean hasConnection = connectionItem != null;
        String connectionUuid = hasConnection ? getConnectionUuid(getConnection(connectionItem)) : "";
        boolean isOpen = openConnectionUuids.contains(connectionUuid);
        editButton.setDisable(!hasConnection);
        cloneButton.setDisable(!hasConnection);
        deleteButton.setDisable(!isConnectionItem(selectedItem) || isOpen);
        ConnectionTreeHandler treeHandler = treeHandlersByUuid.get(connectionUuid);
        refreshButton.setDisable(treeHandler == null);
        createDatabaseButton.setDisable(treeHandler == null || !treeHandler.canCreateDatabase());
        disconnectButton.setDisable(!isOpen);
        showTreeStatus(connectionUuid);
        if (!isOpen) return;

        onConnectionFocused.accept(connectionUuid);
        if (treeHandler != null && !isConnectionItem(selectedItem)) treeHandler.onSelected(selectedItem);
    }

    private void applyFilters() {
        clearFiltersButton.setDisable(databaseFilterField.getText().isEmpty() && objectFilterField.getText().isEmpty());
        onFiltersChanged.accept(databaseFilterField.getText(), objectFilterField.getText());
        for (ConnectionTreeHandler treeHandler : treeHandlersByUuid.values()) {
            treeHandler.setFilters(databaseFilterField.getText(), objectFilterField.getText());
        }
    }

    private void setTreeStatus(String connectionUuid, String status) {
        treeStatusesByUuid.put(connectionUuid, status);
        TreeItem<Object> connectionItem = getConnectionItem(getSelectedItem());
        if (connectionItem == null || connectionUuid.equals(getConnectionUuid(getConnection(connectionItem)))) {
            showTreeStatus(connectionUuid);
        }
    }

    /**
     * Una sola linea en la barra (los errores de Connector/J traen varias); el texto entero, en el tooltip.
     */
    private void showTreeStatus(String connectionUuid) {
        String status = treeStatusesByUuid.getOrDefault(connectionUuid, "");
        String firstLine = status.lines().findFirst().orElse("");
        treeStatusLabel.setText(firstLine);
        treeStatusLabel.setTooltip(firstLine.equals(status.trim()) ? null : new Tooltip(status));
    }

    /**
     * Deja elegida solo esa fila: con la seleccion multiple, select() a secas la suma a las que ya hubiera.
     */
    void selectOnly(TreeItem<Object> treeItem) {
        MultipleSelectionModel<TreeItem<Object>> selectionModel = connectionsTreeView.getSelectionModel();
        if (treeItem == null) {
            selectionModel.clearSelection();
            return;
        }
        if (selectionModel.getSelectedItems().size() == 1 && selectionModel.getSelectedItem() == treeItem) return;
        int row = connectionsTreeView.getRow(treeItem);
        if (row >= 0) {
            selectionModel.clearAndSelect(row);
            return;
        }
        selectionModel.clearSelection();
        selectionModel.select(treeItem);
    }

    TreeItem<Object> getSelectedItem() {
        return connectionsTreeView.getSelectionModel().getSelectedItem();
    }

    /**
     * La conexion del nodo elegido: el propio nodo o, si es una BD o una tabla, la conexion de la que cuelga.
     */
    Map<String, Object> getSelectedConnection() {
        TreeItem<Object> connectionItem = getConnectionItem(getSelectedItem());
        return connectionItem == null ? null : getConnection(connectionItem);
    }

    TreeItem<Object> getConnectionItem(TreeItem<Object> treeItem) {
        TreeItem<Object> currentItem = treeItem;
        while (currentItem != null && currentItem != rootItem) {
            if (isConnectionItem(currentItem)) return currentItem;
            currentItem = currentItem.getParent();
        }
        return null;
    }

    ConnectionTreeHandler getTreeHandler(TreeItem<Object> treeItem) {
        TreeItem<Object> connectionItem = getConnectionItem(treeItem);
        if (connectionItem == null) return null;
        return treeHandlersByUuid.get(getConnectionUuid(getConnection(connectionItem)));
    }

    boolean isConnectionItem(TreeItem<Object> treeItem) {
        return treeItem != null && treeItem.getValue() instanceof Map<?, ?>;
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> getConnection(TreeItem<Object> connectionItem) {
        return (Map<String, Object>) connectionItem.getValue();
    }

    String getConnectionUuid(Map<String, Object> connection) {
        return getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    /**
     * "Abrir carpeta contenedora": la carpeta del fichero (elegido en el explorador), o la carpeta misma si la conexion
     * apunta a una carpeta; si ya no existe, la primera de sus padres que si.
     */
    void openContainingFolder(String localPath) {
        try {
            openFolderOf(localPath);
        }
        catch (IllegalArgumentException e) {
            showError(e);
        }
    }
}
