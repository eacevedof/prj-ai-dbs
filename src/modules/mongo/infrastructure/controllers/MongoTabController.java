package modules.mongo.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.components.uuid.UuidGenerator;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.infrastructure.controllers.ConnectionViewController;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.factories.MongoSessionFactory;

import modules.mongo.domain.enums.MongoKeyEnum;
import modules.mongo.domain.services.MongoDatabaseNameValidator;
import modules.mongo.application.finddocuments.FindMongoDocumentsDto;
import modules.mongo.application.finddocuments.FindMongoDocumentsResultDto;
import modules.mongo.application.listcollections.ListMongoCollectionsDto;
import modules.mongo.application.listdatabases.ListMongoDatabasesDto;
import modules.mongo.application.renamedatabase.RenameMongoDatabaseDto;
import modules.mongo.application.savedocument.SaveMongoDocumentDto;
import modules.mongo.application.finddocuments.FindMongoDocumentsService;
import modules.mongo.application.listcollections.ListMongoCollectionsService;
import modules.mongo.application.listdatabases.ListMongoDatabasesService;
import modules.mongo.application.renamedatabase.RenameMongoDatabaseService;
import modules.mongo.application.savedocument.SaveMongoDocumentService;

/**
 * La pestaña de una conexion MongoDB: a la izquierda las BDs y sus colecciones (cargadas al desplegar); a la derecha
 * los documentos de la coleccion elegida (filtro, orden, salto y limite en JSON, como en mongosh), el JSON del
 * documento elegido para editarlo, y una consola tipo mongosh (MongoConsoleController, incluida). Lo que hace red va en
 * segundo plano.
 */
public final class MongoTabController extends AbstractFxController implements ConnectionViewController {

    // el nodo "cargando" de una BD aun sin desplegar (MongoTreeCell lo pinta)
    static final String LOADING = "loading";
    private static final String TAB_PREFIX = "ctab-";

    @FXML
    private MongoConsoleController consoleController;
    @FXML
    private TreeView<MongoNode> databasesTreeView;
    @FXML
    private Label treeStatusLabel;
    @FXML
    private TabPane mongoTabPane;
    @FXML
    private Label collectionLabel;
    @FXML
    private TextField filterField;
    @FXML
    private TextField sortField;
    @FXML
    private TextField skipField;
    @FXML
    private TextField limitField;
    @FXML
    private Button findButton;
    @FXML
    private TableView<List<String>> documentsTableView;
    @FXML
    private TextArea documentArea;
    @FXML
    private Button saveDocumentButton;
    @FXML
    private Button insertDocumentButton;
    @FXML
    private Button deleteDocumentButton;
    @FXML
    private Label documentsStatusLabel;
    private String connectionUuid = "";
    private String tabUuid = "";
    private String browserSessionKey = "";
    private String currentDatabase = "";
    private String currentCollection = "";
    private List<String> documentsJson = List.of();

    @FXML
    private void initialize() {
        databasesTreeView.setRoot(new TreeItem<>());
        databasesTreeView.setCellFactory(treeView -> new MongoTreeCell(this::getDatabaseContextMenu));
        databasesTreeView.getSelectionModel().selectedItemProperty().addListener((observable, oldItem, newItem) -> {
            if (newItem == null || newItem.getValue() == null) return;
            MongoNode mongoNode = newItem.getValue();
            if (mongoNode.collectionName() != null) openCollection(mongoNode.databaseName(), mongoNode.collectionName());
            consoleController.useDatabase(mongoNode.databaseName());
        });
        documentsTableView.getSelectionModel().selectedIndexProperty().addListener((observable, oldIndex, newIndex) -> {
            int index = newIndex.intValue();
            boolean hasDocument = index >= 0 && index < documentsJson.size();
            documentArea.setText(hasDocument ? documentsJson.get(index) : "");
            saveDocumentButton.setDisable(!hasDocument);
            deleteDocumentButton.setDisable(!hasDocument);
        });
        // F2 sobre una BD = "Renombrar BD..."
        databasesTreeView.setOnKeyPressed(keyEvent -> {
            TreeItem<MongoNode> selectedItem = databasesTreeView.getSelectionModel().getSelectedItem();
            if (keyEvent.getCode() != KeyCode.F2 || selectedItem == null || selectedItem.getValue() == null) return;
            MongoNode mongoNode = selectedItem.getValue();
            if (mongoNode.collectionName() != null || mongoNode.isLoading()) return;
            renameDatabase(mongoNode.databaseName());
            keyEvent.consume();
        });
    }

    @Override
    public void setup(Map<String, Object> connection) {
        connectionUuid = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        tabUuid = UuidGenerator.getInstance().getUniqueIdWithPrefix(TAB_PREFIX);
        browserSessionKey = tabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.MONGO_BROWSER;
        String consoleSessionKey = tabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.MONGO_CONSOLE;
        consoleController.setup(connectionUuid, consoleSessionKey, getTrimmedString(connection.get(ConnectionsKeyEnum.DATABASE_NAME)));
        onRefresh();
    }

    @Override
    public void close() {
        startDaemon(() -> MongoSessionFactory.getInstance().closeSessions(tabUuid), "close-mongo-sessions");
    }

    @FXML
    private void onRefresh() {
        treeStatusLabel.setText(__("Leyendo BDs..."));
        runInBackground(
            () -> ListMongoDatabasesService.getInstance().invoke(ListMongoDatabasesDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey
            ))).getDatabaseNames(),
            databaseNames -> {
                TreeItem<MongoNode> root = new TreeItem<>();
                for (String databaseName : databaseNames) root.getChildren().add(getDatabaseItem(databaseName));
                databasesTreeView.setRoot(root);
                treeStatusLabel.setText(__("{0} BD(s)", databaseNames.size()));
            },
            throwable -> treeStatusLabel.setText(getErrorMessage(throwable)),
            "mongo-databases"
        );
    }

    /**
     * Una BD con un hijo "cargando" que, al desplegarla, se cambia por sus colecciones.
     */
    private TreeItem<MongoNode> getDatabaseItem(String databaseName) {
        TreeItem<MongoNode> databaseItem = new TreeItem<>(new MongoNode(databaseName, null, -1, false));
        databaseItem.getChildren().add(new TreeItem<>(new MongoNode(databaseName, LOADING, -1, true)));
        databaseItem.expandedProperty().addListener((observable, wasExpanded, isExpanded) -> {
            if (isExpanded && databaseItem.getChildren().size() == 1 && databaseItem.getChildren().getFirst().getValue().isLoading()) {
                loadCollections(databaseItem, databaseName);
            }
        });
        return databaseItem;
    }

    private void loadCollections(TreeItem<MongoNode> databaseItem, String databaseName) {
        runInBackground(
            () -> ListMongoCollectionsService.getInstance().invoke(ListMongoCollectionsDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "databaseName", databaseName
            ))).getCollections(),
            collections -> {
                List<TreeItem<MongoNode>> collectionItems = new ArrayList<>();
                for (Map<String, Object> collection : collections) {
                    long count = collection.get(MongoKeyEnum.COUNT) instanceof Number number ? number.longValue() : -1;
                    collectionItems.add(new TreeItem<>(new MongoNode(databaseName, String.valueOf(collection.get(MongoKeyEnum.NAME)), count, false)));
                }
                databaseItem.getChildren().setAll(collectionItems);
            },
            throwable -> databaseItem.getChildren().setAll(new TreeItem<>(new MongoNode(databaseName, getErrorMessage(throwable), -1, true))),
            "mongo-collections"
        );
    }

    private void openCollection(String databaseName, String collectionName) {
        currentDatabase = databaseName;
        currentCollection = collectionName;
        collectionLabel.setText(databaseName + "." + collectionName);
        findButton.setDisable(false);
        insertDocumentButton.setDisable(false);
        mongoTabPane.getSelectionModel().selectFirst();
        onFind();
    }

    @FXML
    private void onFind() {
        if (currentCollection.isEmpty()) return;
        documentsStatusLabel.setText(__("Buscando..."));
        String databaseName = currentDatabase;
        String collectionName = currentCollection;
        runInBackground(
            () -> FindMongoDocumentsService.getInstance().invoke(FindMongoDocumentsDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "databaseName", databaseName, "collectionName", collectionName,
                "filterJson", filterField.getText(), "sortJson", sortField.getText(),
                "skip", getInt(skipField.getText().trim()), "limit", getInt(limitField.getText().trim())
            ))),
            this::showDocuments,
            throwable -> documentsStatusLabel.setText(getErrorMessage(throwable)),
            "mongo-find"
        );
    }

    private void showDocuments(FindMongoDocumentsResultDto findMongoDocumentsResultDto) {
        documentsJson = findMongoDocumentsResultDto.getDocumentsJson();
        documentsTableView.getColumns().clear();
        List<String> columns = findMongoDocumentsResultDto.getColumns();
        for (int i = 0; i < columns.size(); i++) {
            int columnIndex = i;
            TableColumn<List<String>, String> tableColumn = new TableColumn<>(columns.get(i));
            tableColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                columnIndex < cellData.getValue().size() ? cellData.getValue().get(columnIndex) : ""
            ));
            tableColumn.setPrefWidth(i == 0 ? 230 : 140);
            documentsTableView.getColumns().add(tableColumn);
        }
        documentsTableView.getItems().setAll(findMongoDocumentsResultDto.getRows());
        documentArea.clear();
        saveDocumentButton.setDisable(true);
        deleteDocumentButton.setDisable(true);
        String total = findMongoDocumentsResultDto.getTotalCount() < 0 ? "?" : String.valueOf(findMongoDocumentsResultDto.getTotalCount());
        documentsStatusLabel.setText(__("{0} de {1} documento(s) · {2} ms", findMongoDocumentsResultDto.getRows().size(), total, findMongoDocumentsResultDto.getElapsedMs()));
    }

    @FXML
    private void onSaveDocument() {
        saveDocument(documentArea.getText(), false, false, false);
    }

    @FXML
    private void onInsertDocument() {
        saveDocument(documentArea.getText(), true, false, false);
    }

    @FXML
    private void onDeleteDocument() {
        if (!isDeleteConfirmed(__("¿Borrar este documento de {0}?", currentDatabase + "." + currentCollection))) return;
        saveDocument(documentArea.getText(), false, true, false);
    }

    /**
     * Guardar, insertar o borrar; en produccion pregunta (428) y se repite confirmado.
     */
    private void saveDocument(String documentJson, boolean isNew, boolean isDelete, boolean isConfirmed) {
        documentsStatusLabel.setText(__("Guardando..."));
        String databaseName = currentDatabase;
        String collectionName = currentCollection;
        runInBackground(
            () -> SaveMongoDocumentService.getInstance().invoke(SaveMongoDocumentDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "databaseName", databaseName, "collectionName", collectionName,
                "documentJson", documentJson, "isNew", isNew, "isDelete", isDelete, "isConfirmed", isConfirmed
            ))),
            saveMongoDocumentResultDto -> {
                onFind();
                documentsStatusLabel.setText(isDelete ? __("Borrado {0}", saveMongoDocumentResultDto.getIdJson()) : isNew ? __("Insertado {0}", saveMongoDocumentResultDto.getIdJson()) : __("Guardado {0}", saveMongoDocumentResultDto.getIdJson()));
            },
            throwable -> {
                if (isPreconditionRequired(throwable) && isProductionConfirmed(__("Operación destructiva en PRODUCCIÓN"), throwable.getMessage())) {
                    saveDocument(documentJson, isNew, isDelete, true);
                    return;
                }
                documentsStatusLabel.setText(getErrorMessage(throwable));
            },
            "mongo-save"
        );
    }

    /**
     * Clic derecho en una BD: "Renombrar BD..." (apagado en admin, local y config) y Refrescar.
     */
    private ContextMenu getDatabaseContextMenu(String databaseName) {
        MenuItem renameMenuItem = new MenuItem(__("Renombrar BD... (F2)"), AppIcon.of(AppIconEnum.EDIT));
        renameMenuItem.setMnemonicParsing(false);
        renameMenuItem.setOnAction(actionEvent -> renameDatabase(databaseName));
        renameMenuItem.setDisable(MongoDatabaseNameValidator.getInstance().isSystemDatabase(databaseName));
        MenuItem refreshMenuItem = new MenuItem(__("Refrescar (F5)"), AppIcon.of(AppIconEnum.REFRESH));
        refreshMenuItem.setMnemonicParsing(false);
        refreshMenuItem.setOnAction(actionEvent -> onRefresh());
        return new ContextMenu(renameMenuItem, new SeparatorMenuItem(), refreshMenuItem);
    }

    /**
     * MongoDB no tiene renameDatabase: se mueven sus colecciones a la BD nueva (RenameMongoDatabaseService). Pide el
     * nombre y avisa de como se hace antes de empezar.
     */
    private void renameDatabase(String databaseName) {
        if (MongoDatabaseNameValidator.getInstance().isSystemDatabase(databaseName)) return;
        TextInputDialog nameDialog = new TextInputDialog(databaseName);
        ThemeComponent.getInstance().applyTo(nameDialog);
        nameDialog.setTitle(__("Renombrar BD..."));
        nameDialog.setHeaderText(__("MongoDB no tiene «renombrar BD»: cada colección de {0} se mueve a la BD nueva (renameCollection, con sus índices) y la vieja desaparece al quedarse vacía.", databaseName));
        nameDialog.setContentText(__("Nombre nuevo de {0}", databaseName));
        if (databasesTreeView.getScene() != null) nameDialog.initOwner(databasesTreeView.getScene().getWindow());
        String newDatabaseName = nameDialog.showAndWait().map(String::trim).orElse("");
        if (newDatabaseName.isEmpty() || newDatabaseName.equals(databaseName)) return;
        runRenameDatabase(databaseName, newDatabaseName, false);
    }

    private void runRenameDatabase(String databaseName, String newDatabaseName, boolean isConfirmed) {
        treeStatusLabel.setText(__("Renombrando {0}...", databaseName));
        runInBackground(
            () -> RenameMongoDatabaseService.getInstance().invoke(RenameMongoDatabaseDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "databaseName", databaseName,
                "newDatabaseName", newDatabaseName, "isConfirmed", isConfirmed
            ))),
            renameMongoDatabaseResultDto -> {
                onRefresh();
                treeStatusLabel.setText(__("BD renombrada: {0} -> {1}", databaseName, newDatabaseName));
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    if (isProductionConfirmed(__("Operación destructiva en PRODUCCIÓN"), throwable.getMessage())) runRenameDatabase(databaseName, newDatabaseName, true);
                    return;
                }
                treeStatusLabel.setText(getErrorMessage(throwable));
                showError(throwable);
                onRefresh();
            },
            "mongo-rename-database"
        );
    }
}
