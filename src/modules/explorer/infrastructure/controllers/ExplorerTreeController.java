package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;
import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.domain.enums.ExplorerNodeTypeEnum;
import modules.explorer.domain.services.DatabaseCreateSqlBuilder;

/**
 * El arbol de objetos de una conexion abierta, colgado bajo su nodo en el panel de conexiones: BD, carpetas, tablas y
 * columnas. Cada nivel se pide al servidor al desplegarlo (en segundo plano), asi un servidor con cientos de BD abre al
 * instante. Seleccionar un nodo hace activa su BD (como SQLyog); doble clic en una tabla, vista o columna inserta su
 * nombre en el editor. Los filtros (BD y objetos) los pone el panel.
 * <p>
 * Es la cara del arbol (ConnectionTreeHandler) y guarda su estado y sus callbacks; el trabajo lo hacen sus partes, en
 * este paquete: ExplorerTreeLoader (lo cargado y los filtros), ExplorerTreeActionsController (crear, renombrar,
 * eliminar...), ExplorerNameDialogController (los nombres que se piden) y ExplorerTreeCellView (celda y menu). El estado
 * que leen es de paquete.
 */
public final class ExplorerTreeController implements ConnectionTreeHandler {

    // lo leen las partes del arbol (mismo paquete)
    TreeItem<Object> rootItem = new TreeItem<>();
    String connectionUuid = "";
    String dbEngine = SqlDialect.MYSQL;
    // motor "Ficheros": su dialecto es SQLite (dbEngine), pero lo que no se puede hacer se explica distinto
    boolean isFilesConnection = false;
    String sessionKey = "";
    TreeView<Object> treeView;
    Supplier<String> activeDatabaseSupplier = () -> "";
    Consumer<String> onUseDatabase = databaseName -> { };
    Consumer<String> onInsertText = text -> { };
    Consumer<String> onExecuteInNewTab = sql -> { };
    BiConsumer<String, String> onShowTableInfo = (databaseName, tableName) -> { };
    BiConsumer<String, String> onShowTableData = (databaseName, tableName) -> { };
    BiConsumer<String, List<String>> onCopyToOtherDatabase = (databaseName, tableNames) -> { };
    Consumer<String> onExportSqlDump = databaseName -> { };
    Consumer<String> onRenameDatabase = databaseName -> { };
    Consumer<String> onDuplicateDatabase = databaseName -> { };
    Consumer<List<String>> onDatabasesLoaded = databaseNames -> { };
    Consumer<String> onExecuteSqlFile = databaseName -> { };
    Runnable onRefreshed = () -> { };
    private Runnable onViewChanged = () -> { };
    private Consumer<String> onStatusChanged = status -> { };

    private final ExplorerTreeLoader treeLoader;
    private final ExplorerTreeActionsController treeActions;
    private final ExplorerTreeCellView treeCellView;

    private ExplorerTreeController() {
        this.treeLoader = new ExplorerTreeLoader(this);
        this.treeActions = new ExplorerTreeActionsController(this, treeLoader);
        this.treeCellView = new ExplorerTreeCellView(this, treeActions);
    }

    /**
     * Una instancia nueva por pestaña de conexion: guarda el estado de su arbol.
     */
    public static ExplorerTreeController getInstance() {
        return new ExplorerTreeController();
    }

    /**
     * Lo llama la pestaña de conexion al abrirse.
     */
    public void setup(
        String connectionUuid,
        String sessionKey,
        Supplier<String> activeDatabaseSupplier,
        Consumer<String> onUseDatabase,
        Consumer<String> onInsertText,
        Consumer<String> onExecuteInNewTab
    ) {
        this.connectionUuid = connectionUuid;
        this.sessionKey = sessionKey;
        this.activeDatabaseSupplier = activeDatabaseSupplier;
        this.onUseDatabase = onUseDatabase;
        this.dbEngine = TargetSessionFactory.getInstance().getDbEngine(connectionUuid);
        this.onInsertText = onInsertText;
        this.onExecuteInNewTab = onExecuteInNewTab;
    }

    /**
     * Que hacer con "Info" de una tabla o vista (bd, tabla): la pestaña de conexion abre la pestaña Info.
     */
    public void setOnShowTableInfo(BiConsumer<String, String> onShowTableInfo) {
        this.onShowTableInfo = onShowTableInfo;
    }

    /**
     * Que hacer con "Ver datos" (F11) de una tabla o vista: la pestaña de conexion abre su pestaña Datos.
     */
    public void setOnShowTableData(BiConsumer<String, String> onShowTableData) {
        this.onShowTableData = onShowTableData;
    }

    /**
     * Feature 29, "Copiar BD/tablas a otro servidor/BD" (bd, tablas; sin tablas = la BD entera): la pestaña de conexion
     * abre el dialogo de copia.
     */
    public void setOnCopyToOtherDatabase(BiConsumer<String, List<String>> onCopyToOtherDatabase) {
        this.onCopyToOtherDatabase = onCopyToOtherDatabase;
    }

    /**
     * Cada vez que se leen las BD de la conexion (al abrirla y al refrescarla): el desplegable de la BD activa.
     */
    public void setOnDatabasesLoaded(Consumer<List<String>> onDatabasesLoaded) {
        this.onDatabasesLoaded = onDatabasesLoaded;
    }

    /**
     * "Renombrar BD..." del menu de la BD (MySQL): lo abre la pestaña de conexion, que tiene el dialogo.
     */
    public void setOnRenameDatabase(Consumer<String> onRenameDatabase) {
        this.onRenameDatabase = onRenameDatabase;
    }

    /**
     * "Duplicar BD..." del menu de la BD (cualquier motor SQL): la copia en el mismo servidor; lo abre la pestaña de conexion, que
     * tiene el dialogo de copia.
     */
    public void setOnDuplicateDatabase(Consumer<String> onDuplicateDatabase) {
        this.onDuplicateDatabase = onDuplicateDatabase;
    }

    /**
     * La conexion es de "Ficheros" (su SQLite de trabajo): los menus apagados lo dicen con su motivo, no con el de SQLite.
     */
    public void setFilesConnection(boolean isFilesConnection) {
        this.isFilesConnection = isFilesConnection;
    }

    public void setOnExportSqlDump(Consumer<String> onExportSqlDump) {
        this.onExportSqlDump = onExportSqlDump;
    }

    public void setOnExecuteSqlFile(Consumer<String> onExecuteSqlFile) {
        this.onExecuteSqlFile = onExecuteSqlFile;
    }

    /**
     * Tras Refrescar (F5): la pestaña de conexion olvida su cache de esquema del autocompletado.
     */
    public void setOnRefreshed(Runnable onRefreshed) {
        this.onRefreshed = onRefreshed;
    }

    @Override
    public void attach(TreeItem<Object> connectionItem, Runnable onViewChanged, Consumer<String> onStatusChanged) {
        this.rootItem = connectionItem;
        this.onViewChanged = onViewChanged;
        this.onStatusChanged = onStatusChanged;
        rootItem.getChildren().setAll(treeLoader.getLoadingItem(__("Cargando bases de datos...")));
        rootItem.setExpanded(true);
        treeLoader.loadDatabases();
    }

    /**
     * Pide las BD al servidor y las pinta. Las que ya estaban desplegadas se recargan cerradas.
     */
    public void loadDatabases() {
        treeLoader.loadDatabases();
    }

    /**
     * Repinta (negrita) la BD activa: la cambia el arbol, un USE en el editor o el selector de la pestaña.
     */
    public void refreshActiveDatabase() {
        onViewChanged.run();
    }

    /**
     * Al cerrar la pestaña: la conexion se queda en el panel, sin hijos.
     */
    public void detach() {
        rootItem.getChildren().clear();
        treeLoader.clear();
    }

    @Override
    public void setFilters(String databaseFilter, String objectFilter) {
        treeLoader.setFilters(databaseFilter, objectFilter);
    }

    @Override
    public void refresh(TreeItem<Object> treeItem) {
        onRefreshed.run();
        TreeItem<Object> databaseItem = treeLoader.getDatabaseItem(treeItem);
        if (databaseItem == null) {
            treeLoader.loadDatabases();
            return;
        }
        treeLoader.reloadItem(databaseItem);
    }

    @Override
    public void onSelected(TreeItem<Object> treeItem) {
        ExplorerNode explorerNode = ExplorerNode.from(treeItem);
        if (explorerNode == null || explorerNode.databaseName().isEmpty()) return;
        onUseDatabase.accept(explorerNode.databaseName());
    }

    @Override
    public void onActivated(TreeItem<Object> treeItem) {
        ExplorerNode explorerNode = ExplorerNode.from(treeItem);
        if (explorerNode == null) return;
        if (List.of(ExplorerNodeTypeEnum.TABLE, ExplorerNodeTypeEnum.VIEW, ExplorerNodeTypeEnum.COLUMN).contains(explorerNode.type())) {
            onInsertText.accept(getQuotedIdentifier(explorerNode.name()));
        }
    }

    @Override
    public String getDragText(TreeItem<Object> treeItem) {
        ExplorerNode explorerNode = ExplorerNode.from(treeItem);
        if (explorerNode == null) return "";
        if (ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) return getQuotedIdentifier(explorerNode.databaseName());
        if (List.of(ExplorerNodeTypeEnum.TABLE, ExplorerNodeTypeEnum.VIEW, ExplorerNodeTypeEnum.COLUMN).contains(explorerNode.type())) {
            return getQuotedIdentifier(explorerNode.name());
        }
        return "";
    }

    @Override
    public void onKeyPressed(TreeItem<Object> treeItem, KeyEvent keyEvent) {
        if (keyEvent.getCode() == KeyCode.F5) {
            refresh(treeItem);
            keyEvent.consume();
            return;
        }
        ExplorerNode explorerNode = ExplorerNode.from(treeItem);
        // Supr sobre una tabla = "Eliminar tabla...": misma confirmacion (No por defecto, nombre en produccion); con
        // varias tablas elegidas, todas
        if (keyEvent.getCode() == KeyCode.DELETE) {
            if (explorerNode != null && ExplorerNodeTypeEnum.TABLE.equals(explorerNode.type())) {
                treeActions.dropTables(getSelectedTableItems(treeItem));
                keyEvent.consume();
            }
            return;
        }
        if (keyEvent.getCode() == KeyCode.F2) {
            if (explorerNode != null && ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) {
                if (!SystemDatabaseDetector.getInstance(dbEngine).isSystemDatabase(explorerNode.databaseName())) treeActions.renameDatabase(explorerNode);
                keyEvent.consume();
            }
            else if (explorerNode != null && ExplorerNodeTypeEnum.TABLE.equals(explorerNode.type())) {
                treeActions.renameTable(treeItem, explorerNode, false);
                keyEvent.consume();
            }
            else if (explorerNode != null && ExplorerNodeTypeEnum.COLUMN.equals(explorerNode.type())) {
                treeActions.renameColumn(treeItem, explorerNode, null, false);
                keyEvent.consume();
            }
            return;
        }
        if (keyEvent.getCode() != KeyCode.F11) return;
        if (explorerNode != null && explorerNode.isTableOrView()) {
            onShowTableData.accept(explorerNode.databaseName(), explorerNode.name());
            keyEvent.consume();
        }
    }

    @Override
    public void updateCell(TreeCell<Object> treeCell, TreeItem<Object> treeItem) {
        treeCellView.updateCell(treeCell, treeItem);
    }

    @Override
    public boolean canCreateDatabase() {
        return DatabaseCreateSqlBuilder.getInstance(dbEngine).isSupported();
    }

    /**
     * El "Create Database" de SQLyog; al crearla se recargan las BD de la conexion.
     */
    @Override
    public void createDatabase(String connectionName) {
        treeActions.createDatabase(connectionName);
    }

    /**
     * Las tablas elegidas a la vez (Ctrl o Mayus + clic) de la misma BD que tableItem, en el orden del arbol, si
     * tableItem es una de ellas y hay mas de una; si no, solo tableItem. Lo que no es una tabla, lo de otra BD y lo de
     * otra conexion no cuenta.
     */
    List<TreeItem<Object>> getSelectedTableItems(TreeItem<Object> tableItem) {
        ExplorerNode tableNode = ExplorerNode.from(tableItem);
        if (treeView == null || tableNode == null) return List.of(tableItem);
        List<TreeItem<Object>> selectedTableItems = new ArrayList<>();
        for (TreeItem<Object> selectedItem : treeView.getSelectionModel().getSelectedItems()) {
            ExplorerNode selectedNode = ExplorerNode.from(selectedItem);
            if (selectedNode == null || !ExplorerNodeTypeEnum.TABLE.equals(selectedNode.type())) continue;
            if (!selectedNode.databaseName().equals(tableNode.databaseName())) continue;
            TreeItem<Object> databaseItem = treeLoader.getDatabaseItem(selectedItem);
            if (databaseItem == null || databaseItem.getParent() != rootItem) continue;
            selectedTableItems.add(selectedItem);
        }
        if (selectedTableItems.size() < 2 || !selectedTableItems.contains(tableItem)) return List.of(tableItem);
        return selectedTableItems;
    }

    /**
     * Los nombres de las tablas de esas filas (las de una carpeta o las elegidas), en su orden. Los nodos que no son
     * tablas (Cargando..., Error) no cuentan: con su nombre vacio la lista significaria "la BD entera".
     */
    List<String> getTableNames(List<TreeItem<Object>> treeItems) {
        List<String> tableNames = new ArrayList<>();
        for (TreeItem<Object> treeItem : treeItems) {
            ExplorerNode explorerNode = ExplorerNode.from(treeItem);
            if (explorerNode != null && ExplorerNodeTypeEnum.TABLE.equals(explorerNode.type())) tableNames.add(explorerNode.name());
        }
        return tableNames;
    }

    /**
     * Los nombres de las tablas que se ven bajo una BD: las de su carpeta de tablas (la primera carpeta cuyo childType
     * es TABLE). Lista vacia si la BD no esta desplegada, si su carga fallo o si el filtro de objetos oculta la carpeta.
     */
    List<String> getDatabaseTableNames(TreeItem<Object> databaseItem) {
        for (TreeItem<Object> childItem : databaseItem.getChildren()) {
            ExplorerNode explorerNode = ExplorerNode.from(childItem);
            if (explorerNode == null) continue;
            if (!ExplorerNodeTypeEnum.FOLDER.equals(explorerNode.type())) continue;
            if (!ExplorerNodeTypeEnum.TABLE.equals(explorerNode.childType())) continue;
            return getTableNames(childItem.getChildren());
        }
        return List.of();
    }

    void setStatus(String status) {
        onStatusChanged.accept(status);
    }

    String getConnectionName() {
        return rootItem.getValue() instanceof Map<?, ?> connection ? getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME)) : "";
    }

    String getQuotedIdentifier(String identifier) {
        return SqlIdentifierQuoter.getInstance(dbEngine).getQuoted(identifier);
    }
}
