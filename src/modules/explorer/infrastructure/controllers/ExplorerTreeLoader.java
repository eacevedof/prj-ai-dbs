package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.scene.control.IndexedCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.skin.VirtualFlow;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.infrastructure.controllers.MissingSqliteFileController;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerNodeTypeEnum;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsResultDto;
import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.listtablecolumns.ListTableColumnsDto;
import modules.explorer.application.listdatabaseobjects.ListDatabaseObjectsService;
import modules.explorer.application.listdatabases.ListDatabasesService;
import modules.explorer.application.listtablecolumns.ListTableColumnsService;

/**
 * Lo que tiene cargado el arbol de objetos de ExplorerTreeController y como se pide: las BD, sus carpetas y objetos y
 * las columnas de cada tabla, nivel a nivel al desplegarlo (en segundo plano), y los filtros de BD y de objetos sobre
 * lo ya cargado. Tambien recargar una BD dejando el arbol como estaba.
 */
final class ExplorerTreeLoader extends AbstractFxController {

    private final ExplorerTreeController tree;
    private final Map<String, TreeItem<Object>> databaseItemsByName = new LinkedHashMap<>();
    /**
     * Lo cargado de cada BD sin filtrar: sus carpetas y, de cada carpeta, todos sus objetos. El filtro de objetos
     * ensena un subconjunto y lo devuelve entero al vaciarlo, sin volver a pedirlo al servidor.
     */
    private final Map<TreeItem<Object>, List<TreeItem<Object>>> foldersByDatabaseItem = new HashMap<>();
    private final Map<TreeItem<Object>, List<TreeItem<Object>>> childrenByFolderItem = new HashMap<>();
    private String databaseFilter = "";
    private String objectFilter = "";

    ExplorerTreeLoader(ExplorerTreeController tree) {
        this.tree = tree;
    }

    /**
     * Pide las BD al servidor y las pinta. Las que ya estaban desplegadas se recargan cerradas.
     */
    void loadDatabases() {
        ListDatabasesDto listDatabasesDto = ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey
        ));
        tree.setStatus(__("Cargando bases de datos..."));
        runInBackground(
            () -> ListDatabasesService.getInstance().invoke(listDatabasesDto).getDatabaseNames(),
            databaseNames -> {
                databaseItemsByName.clear();
                foldersByDatabaseItem.clear();
                childrenByFolderItem.clear();
                for (String databaseName : databaseNames) {
                    databaseItemsByName.put(databaseName, getLazyItem(ExplorerNode.of(ExplorerNodeTypeEnum.DATABASE, databaseName, databaseName, databaseName)));
                }
                showDatabases();
                tree.setStatus(__("{0} BD", databaseNames.size()));
                tree.onDatabasesLoaded.accept(List.copyOf(databaseNames));
            },
            throwable -> {
                // SQLite local con un fichero que no existe: se ofrece crearlo vacio y se vuelve a cargar
                if (MissingSqliteFileController.getInstance().isFileCreated(throwable)) {
                    loadDatabases();
                    return;
                }
                tree.rootItem.getChildren().setAll(getErrorItem(getErrorMessage(throwable)));
                tree.setStatus(getErrorMessage(throwable));
            },
            "load-databases"
        );
    }

    /**
     * Al cerrar la pestaña: olvida lo cargado.
     */
    void clear() {
        databaseItemsByName.clear();
        foldersByDatabaseItem.clear();
        childrenByFolderItem.clear();
    }

    void setFilters(String databaseFilter, String objectFilter) {
        String newDatabaseFilter = getNormalizedFilter(databaseFilter);
        String newObjectFilter = getNormalizedFilter(objectFilter);
        boolean isDatabaseFilterChanged = !newDatabaseFilter.equals(this.databaseFilter);
        boolean isObjectFilterChanged = !newObjectFilter.equals(this.objectFilter);
        this.databaseFilter = newDatabaseFilter;
        this.objectFilter = newObjectFilter;
        if (isDatabaseFilterChanged && !databaseItemsByName.isEmpty()) showDatabases();
        if (!isObjectFilterChanged) return;
        for (TreeItem<Object> databaseItem : foldersByDatabaseItem.keySet()) {
            showDatabaseObjects(databaseItem);
        }
    }

    private void showDatabases() {
        List<TreeItem<Object>> visibleItems = new ArrayList<>();
        for (Map.Entry<String, TreeItem<Object>> entry : databaseItemsByName.entrySet()) {
            if (databaseFilter.isEmpty() || entry.getKey().toLowerCase(Locale.ROOT).contains(databaseFilter)) {
                visibleItems.add(entry.getValue());
            }
        }
        tree.rootItem.getChildren().setAll(visibleItems);
    }

    /**
     * Segundo nivel del filtro: dentro de cada BD ya desplegada, solo los objetos cuyo nombre contiene el texto. Con
     * filtro, las carpetas sin coincidencias se ocultan, las demas se abren y su contador dice "visibles/total".
     */
    private void showDatabaseObjects(TreeItem<Object> databaseItem) {
        List<TreeItem<Object>> folderItems = foldersByDatabaseItem.get(databaseItem);
        if (folderItems == null) return;
        List<TreeItem<Object>> visibleFolderItems = new ArrayList<>();
        for (TreeItem<Object> folderItem : folderItems) {
            List<TreeItem<Object>> allChildren = childrenByFolderItem.getOrDefault(folderItem, List.of());
            List<TreeItem<Object>> visibleChildren = new ArrayList<>();
            for (TreeItem<Object> childItem : allChildren) {
                if (objectFilter.isEmpty() || ExplorerNode.from(childItem).name().toLowerCase(Locale.ROOT).contains(objectFilter)) {
                    visibleChildren.add(childItem);
                }
            }
            folderItem.getChildren().setAll(visibleChildren);
            ExplorerNode folderNode = ExplorerNode.from(folderItem);
            String count = objectFilter.isEmpty() ? String.valueOf(allChildren.size()) : visibleChildren.size() + "/" + allChildren.size();
            folderItem.setValue(folderNode.withLabel(folderNode.name() + " (" + count + ")"));
            if (objectFilter.isEmpty()) {
                visibleFolderItems.add(folderItem);
                continue;
            }
            if (visibleChildren.isEmpty()) continue;
            folderItem.setExpanded(true);
            visibleFolderItems.add(folderItem);
        }
        databaseItem.getChildren().setAll(visibleFolderItems);
    }

    private String getNormalizedFilter(String filter) {
        return filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Un nodo que se carga al desplegarlo: lleva un hijo "Cargando..." para que se vea el triangulo.
     */
    private TreeItem<Object> getLazyItem(ExplorerNode explorerNode) {
        TreeItem<Object> lazyItem = new TreeItem<>(explorerNode);
        lazyItem.getChildren().add(getLoadingItem(__("Cargando...")));
        lazyItem.expandedProperty().addListener((observable, wasExpanded, isExpanded) -> {
            if (isExpanded && !ExplorerNode.from(lazyItem).isLoaded()) {
                loadChildren(lazyItem);
            }
        });
        return lazyItem;
    }

    TreeItem<Object> getLoadingItem(String text) {
        return new TreeItem<>(ExplorerNode.of(ExplorerNodeTypeEnum.LOADING, "", "", text));
    }

    /**
     * Un fallo al cargar, en rojo con su icono: la primera linea en el arbol y el mensaje entero en el tooltip.
     */
    private TreeItem<Object> getErrorItem(String errorMessage) {
        String firstLine = errorMessage.lines().findFirst().orElse("");
        return new TreeItem<>(ExplorerNode.of(ExplorerNodeTypeEnum.ERROR, "", errorMessage, __("Error: {0}", firstLine)));
    }

    void reloadItem(TreeItem<Object> lazyItem) {
        reloadItem(lazyItem, () -> { });
    }

    /**
     * onLoaded: cuando una BD desplegada ya tiene sus objetos (no se llama si no estaba desplegada o falla).
     */
    private void reloadItem(TreeItem<Object> lazyItem, Runnable onLoaded) {
        forgetDatabaseObjects(lazyItem);
        lazyItem.setValue(ExplorerNode.from(lazyItem).withLoaded(false));
        lazyItem.getChildren().setAll(getLoadingItem(__("Cargando...")));
        if (!lazyItem.isExpanded()) return;
        ExplorerNode explorerNode = ExplorerNode.from(lazyItem);
        if (!ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) {
            loadChildren(lazyItem);
            return;
        }
        lazyItem.setValue(explorerNode.withLoaded(true));
        loadDatabaseObjects(lazyItem, explorerNode.databaseName(), onLoaded);
    }

    private void forgetDatabaseObjects(TreeItem<Object> databaseItem) {
        List<TreeItem<Object>> oldFolderItems = foldersByDatabaseItem.remove(databaseItem);
        if (oldFolderItems != null) oldFolderItems.forEach(childrenByFolderItem::remove);
    }

    private void loadChildren(TreeItem<Object> lazyItem) {
        ExplorerNode explorerNode = ExplorerNode.from(lazyItem);
        lazyItem.setValue(explorerNode.withLoaded(true));
        if (ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) {
            loadDatabaseObjects(lazyItem, explorerNode.databaseName(), () -> { });
            return;
        }
        loadTableColumns(lazyItem, explorerNode.databaseName(), explorerNode.name());
    }

    private void loadDatabaseObjects(TreeItem<Object> databaseItem, String databaseName, Runnable onLoaded) {
        ListDatabaseObjectsDto listDatabaseObjectsDto = ListDatabaseObjectsDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", databaseName
        ));
        runInBackground(
            () -> ListDatabaseObjectsService.getInstance().invoke(listDatabaseObjectsDto),
            listDatabaseObjectsResultDto -> {
                forgetDatabaseObjects(databaseItem);
                foldersByDatabaseItem.put(databaseItem, getFolderItems(databaseName, listDatabaseObjectsResultDto));
                showDatabaseObjects(databaseItem);
                onLoaded.run();
            },
            throwable -> showLoadError(databaseItem, throwable),
            "load-database-objects"
        );
    }

    private List<TreeItem<Object>> getFolderItems(String databaseName, ListDatabaseObjectsResultDto listDatabaseObjectsResultDto) {
        return List.of(
            getFolderItem(databaseName, __("Tablas"), ExplorerNodeTypeEnum.TABLE, listDatabaseObjectsResultDto.getTables()),
            getFolderItem(databaseName, __("Vistas"), ExplorerNodeTypeEnum.VIEW, listDatabaseObjectsResultDto.getViews()),
            getFolderItem(databaseName, __("Procedimientos"), ExplorerNodeTypeEnum.PROCEDURE, listDatabaseObjectsResultDto.getProcedures()),
            getFolderItem(databaseName, __("Funciones"), ExplorerNodeTypeEnum.FUNCTION, listDatabaseObjectsResultDto.getFunctions()),
            getFolderItem(databaseName, __("Triggers"), ExplorerNodeTypeEnum.TRIGGER, listDatabaseObjectsResultDto.getTriggers())
        );
    }

    /**
     * Tablas y vistas se despliegan a sus columnas; rutinas y triggers son hojas.
     */
    private TreeItem<Object> getFolderItem(String databaseName, String folderLabel, String childType, List<String> childNames) {
        TreeItem<Object> folderItem = new TreeItem<>(ExplorerNode.ofFolder(
            databaseName, folderLabel, folderLabel + " (" + childNames.size() + ")", childType
        ));
        boolean hasColumns = ExplorerNodeTypeEnum.TABLE.equals(childType) || ExplorerNodeTypeEnum.VIEW.equals(childType);
        List<TreeItem<Object>> childItems = new ArrayList<>();
        for (String childName : childNames) {
            ExplorerNode childNode = ExplorerNode.of(childType, databaseName, childName, childName);
            childItems.add(hasColumns ? getLazyItem(childNode) : new TreeItem<>(childNode));
        }
        childrenByFolderItem.put(folderItem, childItems);
        return folderItem;
    }

    private void loadTableColumns(TreeItem<Object> tableItem, String databaseName, String tableName) {
        ListTableColumnsDto listTableColumnsDto = ListTableColumnsDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", databaseName,
            "tableName", tableName
        ));
        runInBackground(
            () -> ListTableColumnsService.getInstance().invoke(listTableColumnsDto).getColumns(),
            columns -> {
                List<TreeItem<Object>> columnItems = new ArrayList<>();
                for (Map<String, Object> column : columns) {
                    columnItems.add(new TreeItem<>(ExplorerNode.ofColumn(
                        databaseName, getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_NAME)), getColumnLabel(column), ExplorerKeyEnum.COLUMN_KEY_PRIMARY.equals(getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_KEY)))
                    )));
                }
                tableItem.getChildren().setAll(columnItems);
            },
            throwable -> showLoadError(tableItem, throwable),
            "load-table-columns"
        );
    }

    /**
     * Recarga la BD y, al llegar sus objetos, vuelve a desplegar las carpetas y tablas que lo estaban, elige el objeto
     * indicado (la tabla recien creada) y deja arriba la misma fila que antes.
     */
    void reloadKeepingView(TreeItem<Object> databaseItem, String selectType, String selectName) {
        if (databaseItem == null) return;
        Set<String> expandedKeys = new HashSet<>();
        for (TreeItem<Object> folderItem : foldersByDatabaseItem.getOrDefault(databaseItem, List.of())) {
            if (folderItem.isExpanded()) expandedKeys.add(getViewKey(ExplorerNode.from(folderItem)));
            for (TreeItem<Object> childItem : childrenByFolderItem.getOrDefault(folderItem, List.of())) {
                if (childItem.isExpanded()) expandedKeys.add(getViewKey(ExplorerNode.from(childItem)));
            }
        }
        int firstVisibleRow = getFirstVisibleRow();
        tree.onRefreshed.run();
        reloadItem(databaseItem, () -> {
            TreeItem<Object> itemToSelect = null;
            for (TreeItem<Object> folderItem : foldersByDatabaseItem.getOrDefault(databaseItem, List.of())) {
                if (expandedKeys.contains(getViewKey(ExplorerNode.from(folderItem)))) folderItem.setExpanded(true);
                for (TreeItem<Object> childItem : childrenByFolderItem.getOrDefault(folderItem, List.of())) {
                    ExplorerNode childNode = ExplorerNode.from(childItem);
                    if (expandedKeys.contains(getViewKey(childNode))) childItem.setExpanded(true);
                    if (childNode.type().equals(selectType) && childNode.name().equals(selectName)) itemToSelect = childItem;
                }
            }
            if (tree.treeView == null) return;
            if (itemToSelect != null) {
                if (itemToSelect.getParent() != null) itemToSelect.getParent().setExpanded(true);
                // la seleccion es multiple: sin limpiarla, la fila se sumaria a las ya elegidas
                tree.treeView.getSelectionModel().clearSelection();
                tree.treeView.getSelectionModel().select(itemToSelect);
            }
            if (firstVisibleRow >= 0) tree.treeView.scrollTo(firstVisibleRow);
        });
    }

    private String getViewKey(ExplorerNode explorerNode) {
        return explorerNode.type() + "|" + explorerNode.name();
    }

    /**
     * La fila que se ve arriba del todo en el arbol; -1 si aun no hay arbol pintado.
     */
    private int getFirstVisibleRow() {
        if (tree.treeView == null) return -1;
        if (!(tree.treeView.lookup(".virtual-flow") instanceof VirtualFlow<?> virtualFlow)) return -1;
        IndexedCell<?> firstVisibleCell = virtualFlow.getFirstVisibleCell();
        return firstVisibleCell == null ? -1 : firstVisibleCell.getIndex();
    }

    /**
     * "id, int unsigned, PK" / "email, varchar(255), null": lo que SQLyog ensena al desplegar Columns.
     */
    private String getColumnLabel(Map<String, Object> column) {
        StringBuilder columnLabel = new StringBuilder(getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_NAME)))
            .append(", ").append(getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_TYPE)));
        String columnKey = getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_KEY));
        if (ExplorerKeyEnum.COLUMN_KEY_PRIMARY.equals(columnKey)) columnLabel.append(", PK");
        if (ExplorerKeyEnum.COLUMN_KEY_UNIQUE.equals(columnKey)) columnLabel.append(", UNIQUE");
        if (getBool(column.get(ExplorerKeyEnum.IS_NULLABLE))) columnLabel.append(", null");
        return columnLabel.toString();
    }

    /**
     * El error se queda como hijo del nodo (se ve donde se pidio) y el nodo queda para reintentar con Refrescar.
     */
    private void showLoadError(TreeItem<Object> lazyItem, Throwable throwable) {
        lazyItem.setValue(ExplorerNode.from(lazyItem).withLoaded(false));
        lazyItem.getChildren().setAll(getErrorItem(getErrorMessage(throwable)));
        tree.setStatus(getErrorMessage(throwable));
    }

    /**
     * La BD del nodo subiendo por el arbol; null si el nodo es la conexion (o esta por encima de las BD).
     */
    TreeItem<Object> getDatabaseItem(TreeItem<Object> treeItem) {
        TreeItem<Object> currentItem = treeItem;
        while (currentItem != null) {
            ExplorerNode explorerNode = ExplorerNode.from(currentItem);
            if (explorerNode == null) return null;
            if (ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) return currentItem;
            currentItem = currentItem.getParent();
        }
        return null;
    }
}
