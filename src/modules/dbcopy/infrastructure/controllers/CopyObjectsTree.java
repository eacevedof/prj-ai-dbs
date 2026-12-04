package modules.dbcopy.infrastructure.controllers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.scene.control.CheckBoxTreeItem;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

import modules.dbcopy.domain.enums.DbCopyObjectTypeEnum;
import modules.dbcopy.application.listcopyobjects.ListCopyObjectsResultDto;
import modules.dbcopy.infrastructure.views.DbCopyObjectTypeView;

/**
 * El arbol de objetos a copiar del dialogo (CopyDatabaseDialogController): una carpeta por tipo con casillas, toda la
 * BD o solo las tablas elegidas marcadas, y lo marcado como [tipo => [nombres]] para CopyDatabaseService.
 */
final class CopyObjectsTree {

    private final Map<String, CheckBoxTreeItem<String>> folderItemsByType = new LinkedHashMap<>();

    /**
     * preselectedTables vacio = toda la BD marcada; si no, solo esas tablas.
     */
    void showSourceObjects(TreeView<String> objectsTreeView, ListCopyObjectsResultDto listCopyObjectsResultDto, List<String> preselectedTables) {
        TreeItem<String> rootItem = objectsTreeView.getRoot();
        rootItem.getChildren().clear();
        folderItemsByType.clear();
        boolean isWholeDatabase = preselectedTables.isEmpty();
        for (String objectType : DbCopyObjectTypeEnum.VALUES) {
            List<String> names = listCopyObjectsResultDto.getNames(objectType);
            CheckBoxTreeItem<String> folderItem = new CheckBoxTreeItem<>(
                DbCopyObjectTypeView.getInstance().getFolderLabel(objectType) + " (" + names.size() + ")", DbCopyObjectTypeView.getInstance().getTypeIcon(objectType)
            );
            for (String name : names) {
                CheckBoxTreeItem<String> objectItem = new CheckBoxTreeItem<>(name, DbCopyObjectTypeView.getInstance().getTypeIcon(objectType));
                // se marca despues de colgarlo: asi la carpeta se entera y queda marcada o a medias
                folderItem.getChildren().add(objectItem);
                objectItem.setSelected(isWholeDatabase || (DbCopyObjectTypeEnum.TABLE.equals(objectType) && preselectedTables.contains(name)));
            }
            folderItem.setExpanded(DbCopyObjectTypeEnum.TABLE.equals(objectType) && !isWholeDatabase);
            folderItemsByType.put(objectType, folderItem);
            rootItem.getChildren().add(folderItem);
        }
    }

    /**
     * Entre motores solo se copian tablas: lo demas se desmarca.
     */
    void uncheckAllButTables() {
        folderItemsByType.forEach((objectType, folderItem) -> {
            if (DbCopyObjectTypeEnum.TABLE.equals(objectType)) return;
            folderItem.setSelected(false);
            for (TreeItem<String> objectItem : folderItem.getChildren()) {
                if (objectItem instanceof CheckBoxTreeItem<String> checkBoxItem) checkBoxItem.setSelected(false);
            }
        });
    }

    /**
     * [tipo => [nombres marcados]].
     */
    Map<String, Object> getCheckedObjects(boolean isBetweenEngines) {
        Map<String, Object> checkedObjects = new LinkedHashMap<>();
        folderItemsByType.forEach((objectType, folderItem) -> {
            List<String> names = new ArrayList<>();
            if (isBetweenEngines && !DbCopyObjectTypeEnum.TABLE.equals(objectType)) {
                checkedObjects.put(objectType, names);
                return;
            }
            for (TreeItem<String> objectItem : folderItem.getChildren()) {
                if (objectItem instanceof CheckBoxTreeItem<String> checkBoxItem && checkBoxItem.isSelected()) names.add(objectItem.getValue());
            }
            checkedObjects.put(objectType, names);
        });
        return checkedObjects;
    }
}
