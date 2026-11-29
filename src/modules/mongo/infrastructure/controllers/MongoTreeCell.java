package modules.mongo.infrastructure.controllers;

import java.util.function.Function;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.TreeCell;

import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;

import static core.config.Global.__;

/**
 * Una fila del arbol de MongoTabController: la BD (con su menu), la coleccion con su recuento o el aviso de cargando o
 * de error.
 */
final class MongoTreeCell extends TreeCell<MongoNode> {

    private final Function<String, ContextMenu> databaseContextMenuFactory;

    MongoTreeCell(Function<String, ContextMenu> databaseContextMenuFactory) {
        this.databaseContextMenuFactory = databaseContextMenuFactory;
    }

    @Override
    protected void updateItem(MongoNode mongoNode, boolean isEmpty) {
        super.updateItem(mongoNode, isEmpty);
        if (isEmpty || mongoNode == null) {
            setText(null);
            setGraphic(null);
            setContextMenu(null);
            return;
        }
        setMnemonicParsing(false);
        setContextMenu(mongoNode.collectionName() == null && !mongoNode.isLoading() ? databaseContextMenuFactory.apply(mongoNode.databaseName()) : null);
        if (mongoNode.isLoading()) {
            setText(MongoTabController.LOADING.equals(mongoNode.collectionName()) ? __("Cargando...") : mongoNode.collectionName());
            setGraphic(null);
            return;
        }
        if (mongoNode.collectionName() == null) {
            setText(mongoNode.databaseName());
            setGraphic(AppIcon.of(AppIconEnum.DATABASE));
            return;
        }
        setText(mongoNode.collectionName() + (mongoNode.count() >= 0 ? " (" + mongoNode.count() + ")" : ""));
        setGraphic(AppIcon.of(AppIconEnum.TABLE));
    }
}
