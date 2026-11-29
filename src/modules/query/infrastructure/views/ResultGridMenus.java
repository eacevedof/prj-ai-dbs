package modules.query.infrastructure.views;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;

import static core.config.Global.__;

import modules.query.domain.enums.GridFilterOperatorEnum;
import modules.query.domain.enums.ResultExportFormatEnum;

/**
 * Los menus contextuales de ResultGridPane, los de SQLyog: el de la rejilla (editar, NULL/vacio/DEFAULT, quitar orden,
 * Filtro, Exportar, Copiar), el de la esquina (exportar en un formato) y el del numero de fila. Lo que no se puede hacer
 * se ve apagado; en solo lectura, en vez de las opciones de editar, por que no se edita.
 */
final class ResultGridMenus {

    private final ResultGridPane grid;

    ResultGridMenus(ResultGridPane grid) {
        this.grid = grid;
    }

    /**
     * El menu de SQLyog: editar (si la rejilla es editable), quitar el orden, filtrar por el valor de la celda,
     * exportar, copiar y duplicar. Lo que no se puede hacer se ve apagado.
     */
    ContextMenu getGridContextMenu() {
        MenuItem viewMenuItem = new MenuItem(__("Ver valor"), AppIcon.of(AppIconEnum.SEARCH));
        viewMenuItem.setOnAction(actionEvent -> {
            ResultGridPane.FocusedCell focusedCell = grid.getFocusedCell();
            if (focusedCell != null) grid.onCellOpened.open(focusedCell.columnName(), focusedCell.value());
        });
        MenuItem addMenuItem = new MenuItem(__("Insertar fila nueva"), AppIcon.of(AppIconEnum.ADD_ROW));
        addMenuItem.setOnAction(actionEvent -> grid.addNewRow());
        MenuItem saveMenuItem = new MenuItem(__("Guardar cambios (Ctrl+S)"), AppIcon.of(AppIconEnum.SAVE));
        saveMenuItem.setOnAction(actionEvent -> {
            if (grid.onSaveRequested != null) grid.onSaveRequested.run();
        });
        MenuItem deleteMenuItem = new MenuItem(__("Borrar / recuperar fila(s) seleccionada(s) (Supr)"), AppIcon.of(AppIconEnum.DELETE));
        deleteMenuItem.setOnAction(actionEvent -> grid.deleteSelectedRows());
        MenuItem discardMenuItem = new MenuItem(__("Cancelar cambios"), AppIcon.of(AppIconEnum.DISCARD));
        discardMenuItem.setOnAction(actionEvent -> {
            if (grid.onDiscardRequested != null) grid.onDiscardRequested.run();
        });

        MenuItem emptyMenuItem = new MenuItem(__("Poner cadena vacía"));
        emptyMenuItem.setOnAction(actionEvent -> grid.setSelectedCellsEmpty());
        MenuItem nullMenuItem = new MenuItem(__("Poner NULL"), AppIcon.of(AppIconEnum.SET_NULL));
        nullMenuItem.setOnAction(actionEvent -> grid.setSelectedCellsNull());
        MenuItem defaultMenuItem = new MenuItem(__("Poner DEFAULT"));
        defaultMenuItem.setOnAction(actionEvent -> grid.setSelectedCellsDefault());

        MenuItem unsortMenuItem = new MenuItem(__("Quitar orden"));
        unsortMenuItem.setOnAction(actionEvent -> grid.resultTableView.getSortOrder().clear());

        Menu filterMenu = new Menu(__("Filtro"));

        MenuItem exportMenuItem = new MenuItem(__("Exportar las filas como... (Ctrl+Shift+E)"), AppIcon.of(AppIconEnum.SAVE));
        exportMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(null));

        MenuItem copyCellsMenuItem = new MenuItem(__("Celdas seleccionadas (Ctrl+C)"));
        copyCellsMenuItem.setOnAction(actionEvent -> grid.rowsExporter.copySelectedCells());
        MenuItem copyRowsMenuItem = new MenuItem(__("Filas seleccionadas"));
        copyRowsMenuItem.setOnAction(actionEvent -> grid.rowsExporter.copySelectedRows());
        MenuItem copyAllMenuItem = new MenuItem(__("Todas las filas con tabuladores y cabecera"));
        copyAllMenuItem.setOnAction(actionEvent -> grid.rowsExporter.copyAllRows());
        MenuItem copyColumnNameMenuItem = new MenuItem(__("Nombre de la columna"));
        copyColumnNameMenuItem.setOnAction(actionEvent -> {
            ResultGridPane.FocusedCell focusedCell = grid.getFocusedCell();
            if (focusedCell != null) grid.rowsExporter.putInClipboard(focusedCell.columnName());
        });
        Menu copyMenu = new Menu(__("Copiar"), AppIcon.of(AppIconEnum.COPY), copyCellsMenuItem, copyRowsMenuItem, copyAllMenuItem, copyColumnNameMenuItem);

        MenuItem duplicateMenuItem = new MenuItem(__("Duplicar fila actual"), AppIcon.of(AppIconEnum.COPY));
        duplicateMenuItem.setOnAction(actionEvent -> grid.duplicateSelectedRow());

        MenuItem readOnlyMenuItem = getReadOnlyMenuItem();
        SeparatorMenuItem editSeparator = new SeparatorMenuItem();
        SeparatorMenuItem cellSeparator = new SeparatorMenuItem();
        ContextMenu contextMenu = new ContextMenu(
            viewMenuItem, new SeparatorMenuItem(),
            readOnlyMenuItem, addMenuItem, saveMenuItem, deleteMenuItem, discardMenuItem, editSeparator,
            emptyMenuItem, nullMenuItem, defaultMenuItem, cellSeparator,
            unsortMenuItem, new SeparatorMenuItem(),
            filterMenu, new SeparatorMenuItem(),
            exportMenuItem, copyMenu, duplicateMenuItem
        );
        contextMenu.setOnShowing(windowEvent -> {
            boolean isEditable = grid.editSession != null;
            boolean hasChanges = isEditable && grid.editSession.hasChanges();
            boolean hasCell = grid.getFocusedCell() != null;
            viewMenuItem.setDisable(!hasCell);
            addMenuItem.setDisable(!isEditable);
            saveMenuItem.setDisable(!hasChanges || grid.onSaveRequested == null);
            deleteMenuItem.setDisable(!isEditable || grid.resultTableView.getSelectionModel().isEmpty());
            discardMenuItem.setDisable(!hasChanges || grid.onDiscardRequested == null);
            emptyMenuItem.setDisable(!isEditable || !hasCell);
            nullMenuItem.setDisable(!isEditable || !hasCell);
            defaultMenuItem.setDisable(!isEditable || !hasCell || !grid.isDefaultSupported);
            unsortMenuItem.setDisable(grid.resultTableView.getSortOrder().isEmpty());
            filterMenu.getItems().setAll(getFilterMenuItems());
            copyRowsMenuItem.setDisable(grid.resultTableView.getSelectionModel().isEmpty());
            copyCellsMenuItem.setDisable(grid.resultTableView.getSelectionModel().isEmpty());
            copyColumnNameMenuItem.setDisable(!hasCell);
            duplicateMenuItem.setDisable(!isEditable || grid.getFocusedRow() == null);
            // si no se edita: en vez de opciones bloqueadas, se dice por que (o donde se edita)
            readOnlyMenuItem.setText(getReadOnlyText());
            readOnlyMenuItem.setVisible(!isEditable);
            for (MenuItem editMenuItem : List.of(addMenuItem, saveMenuItem, deleteMenuItem, discardMenuItem, emptyMenuItem, nullMenuItem, defaultMenuItem, cellSeparator, duplicateMenuItem)) {
                editMenuItem.setVisible(isEditable);
            }
        });
        return contextMenu;
    }

    /**
     * `columna` = valor, <> valor, LIKE %valor%... con el valor de la celda con el foco; y quitar el filtro.
     */
    private List<MenuItem> getFilterMenuItems() {
        List<MenuItem> filterMenuItems = new ArrayList<>();
        ResultGridPane.FocusedCell focusedCell = grid.getFocusedCell();
        if (focusedCell != null) {
            String shownValue = getShortValue(focusedCell.value());
            for (String operator : GridFilterOperatorEnum.VALUES) {
                MenuItem filterMenuItem = new MenuItem(focusedCell.columnName() + " " + operator + " " + shownValue);
                filterMenuItem.setMnemonicParsing(false);
                filterMenuItem.setOnAction(actionEvent -> grid.onColumnFilter.filter(focusedCell.columnName(), operator, focusedCell.value()));
                filterMenuItems.add(filterMenuItem);
            }
            filterMenuItems.add(new SeparatorMenuItem());
        }
        MenuItem resetMenuItem = new MenuItem(__("Quitar filtro"));
        resetMenuItem.setOnAction(actionEvent -> grid.onColumnFilterReset.run());
        filterMenuItems.add(resetMenuItem);
        return filterMenuItems;
    }

    private String getShortValue(String value) {
        if (value == null) return "NULL";
        String oneLine = value.replace('\n', ' ').replace('\r', ' ');
        return "'" + (oneLine.length() > 30 ? oneLine.substring(0, 30) + "..." : oneLine) + "'";
    }

    /**
     * Menu de la esquina: todas las filas que se ven, en el formato elegido.
     */
    ContextMenu getCornerContextMenu() {
        MenuItem selectAllMenuItem = new MenuItem(__("Seleccionar todo"));
        selectAllMenuItem.setOnAction(actionEvent -> grid.rowSelection.selectAllRows());
        MenuItem csvMenuItem = new MenuItem(__("Exportar como CSV..."));
        csvMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.CSV));
        MenuItem sqlMenuItem = new MenuItem(__("Exportar como INSERTs (SQL)..."));
        sqlMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.SQL));
        MenuItem jsonMenuItem = new MenuItem(__("Exportar como JSON..."));
        jsonMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.JSON));
        MenuItem xmlMenuItem = new MenuItem(__("Exportar como XML..."));
        xmlMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.XML));
        MenuItem htmlMenuItem = new MenuItem(__("Exportar como HTML..."));
        htmlMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.HTML));
        MenuItem excelMenuItem = new MenuItem(__("Exportar como Excel XML..."));
        excelMenuItem.setOnAction(actionEvent -> grid.rowsExporter.exportRows(ResultExportFormatEnum.EXCEL_XML));
        MenuItem copyAllMenuItem = new MenuItem(__("Copiar todo con tabuladores y cabecera"));
        copyAllMenuItem.setOnAction(actionEvent -> grid.rowsExporter.copyAllRows());
        return new ContextMenu(
            selectAllMenuItem, new SeparatorMenuItem(),
            csvMenuItem, sqlMenuItem, jsonMenuItem, xmlMenuItem, htmlMenuItem, excelMenuItem, new SeparatorMenuItem(),
            copyAllMenuItem
        );
    }

    /**
     * En una rejilla de solo lectura, en lugar de borrar, duplicar o editar: por que no se edita y, si no hay motivo
     * concreto (p. ej. un JOIN), donde se puede editar.
     */
    private MenuItem getReadOnlyMenuItem() {
        MenuItem readOnlyMenuItem = new MenuItem(getReadOnlyText());
        readOnlyMenuItem.setDisable(true);
        return readOnlyMenuItem;
    }

    private String getReadOnlyText() {
        return grid.readOnlyReason.isEmpty() ? __("Solo lectura: para editar, Ver datos de la tabla (F11)") : grid.readOnlyReason;
    }

    /**
     * Menu del numero de fila: lo que se hace con filas enteras.
     */
    ContextMenu getRowNumberContextMenu() {
        MenuItem deleteMenuItem = new MenuItem(__("Borrar / recuperar fila(s) (Supr)"), AppIcon.of(AppIconEnum.DELETE));
        deleteMenuItem.setOnAction(actionEvent -> grid.deleteSelectedRows());
        MenuItem duplicateMenuItem = new MenuItem(__("Duplicar fila"), AppIcon.of(AppIconEnum.COPY));
        duplicateMenuItem.setOnAction(actionEvent -> grid.duplicateSelectedRow());
        MenuItem copyMenuItem = new MenuItem(__("Copiar fila(s)"));
        copyMenuItem.setOnAction(actionEvent -> grid.rowsExporter.copySelectedRows());
        MenuItem readOnlyMenuItem = getReadOnlyMenuItem();
        SeparatorMenuItem editSeparator = new SeparatorMenuItem();
        ContextMenu contextMenu = new ContextMenu(readOnlyMenuItem, deleteMenuItem, duplicateMenuItem, editSeparator, copyMenuItem);
        contextMenu.setOnShowing(windowEvent -> {
            boolean isEditable = grid.editSession != null;
            readOnlyMenuItem.setText(getReadOnlyText());
            readOnlyMenuItem.setVisible(!isEditable);
            deleteMenuItem.setVisible(isEditable);
            duplicateMenuItem.setVisible(isEditable);
        });
        return contextMenu;
    }
}
