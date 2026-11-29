package modules.explorer.infrastructure.controllers;

import javafx.scene.control.TreeItem;

import modules.explorer.domain.enums.ExplorerNodeTypeEnum;

/**
 * Un nodo del arbol de objetos (ExplorerTreeController). databaseName vacio solo en el de "Cargando..." / error.
 * @param childType    en una carpeta, el tipo de lo que cuelga de ella (la de "Tablas": TABLE); vacio en el resto
 * @param isPrimaryKey en una columna, si es de la clave primaria (el icono de llave); no se deduce de la etiqueta
 */
record ExplorerNode(String type, String databaseName, String name, String label, boolean isLoaded, String childType, boolean isPrimaryKey) {

    static ExplorerNode of(String type, String databaseName, String name, String label) {
        return new ExplorerNode(type, databaseName, name, label, false, "", false);
    }

    static ExplorerNode ofFolder(String databaseName, String name, String label, String childType) {
        return new ExplorerNode(ExplorerNodeTypeEnum.FOLDER, databaseName, name, label, false, childType, false);
    }

    static ExplorerNode ofColumn(String databaseName, String name, String label, boolean isPrimaryKey) {
        return new ExplorerNode(ExplorerNodeTypeEnum.COLUMN, databaseName, name, label, false, "", isPrimaryKey);
    }

    /**
     * El nodo de un item del arbol; null si no es de los de este arbol (la conexion, primer nivel del panel).
     */
    static ExplorerNode from(TreeItem<Object> treeItem) {
        if (treeItem == null) return null;
        return treeItem.getValue() instanceof ExplorerNode explorerNode ? explorerNode : null;
    }

    ExplorerNode withLoaded(boolean isLoaded) {
        return new ExplorerNode(type, databaseName, name, label, isLoaded, childType, isPrimaryKey);
    }

    ExplorerNode withLabel(String newLabel) {
        return new ExplorerNode(type, databaseName, name, newLabel, isLoaded, childType, isPrimaryKey);
    }

    boolean isTableOrView() {
        return ExplorerNodeTypeEnum.TABLE.equals(type) || ExplorerNodeTypeEnum.VIEW.equals(type);
    }
}
