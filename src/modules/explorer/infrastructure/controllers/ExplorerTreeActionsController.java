package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.scene.control.TreeItem;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.enums.ExplorerNodeTypeEnum;
import modules.explorer.domain.services.DatabaseRenameSqlBuilder;
import modules.explorer.domain.services.TableDuplicateSqlBuilder;
import modules.explorer.domain.services.TableNameValidator;
import modules.explorer.domain.services.TableSelectSqlBuilder;
import modules.explorer.application.alterdatabasename.AlterDatabaseNameDto;
import modules.explorer.application.dropdatabase.DropDatabaseDto;
import modules.explorer.application.droptable.DropTableDto;
import modules.explorer.application.duplicatetable.DuplicateTableDto;
import modules.explorer.application.listtablecolumns.ListTableColumnsDto;
import modules.explorer.application.renametable.RenameTableDto;
import modules.explorer.application.renametablecolumn.RenameTableColumnDto;
import modules.explorer.application.alterdatabasename.AlterDatabaseNameService;
import modules.explorer.application.dropdatabase.DropDatabaseService;
import modules.explorer.application.droptable.DropTableService;
import modules.explorer.application.duplicatetable.DuplicateTableService;
import modules.explorer.application.listtablecolumns.ListTableColumnsService;
import modules.explorer.application.renametable.RenameTableService;
import modules.explorer.application.renametablecolumn.RenameTableColumnService;

/**
 * Lo que hacen los menus y las teclas del arbol de objetos (ExplorerTreeController) sobre la BD o la tabla: crear,
 * alterar, duplicar, renombrar y eliminar (con la confirmacion de produccion, 428) y el SELECT en pestaña nueva. Al
 * acabar, el arbol se recarga como estaba (ExplorerTreeLoader.reloadKeepingView).
 */
final class ExplorerTreeActionsController extends AbstractFxController {

    private static final int SELECT_LIMIT = 1000;

    private final ExplorerTreeController tree;
    private final ExplorerTreeLoader treeLoader;
    private final ExplorerNameDialogController nameDialogController;

    ExplorerTreeActionsController(ExplorerTreeController tree, ExplorerTreeLoader treeLoader) {
        this.tree = tree;
        this.treeLoader = treeLoader;
        this.nameDialogController = new ExplorerNameDialogController(tree);
    }

    /**
     * El "Create Table" de SQLyog; al crearla, el arbol se recarga como estaba con la tabla nueva elegida.
     */
    void openNewTableEditor(TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        try {
            TableEditorDialogController.openNewTable(
                tree.treeView == null ? null : tree.treeView.getScene().getWindow(), tree.connectionUuid, tree.sessionKey, explorerNode.databaseName(),
                tableName -> {
                    tree.setStatus(__("Tabla creada: {0}", tableName));
                    treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(treeItem), ExplorerNodeTypeEnum.TABLE, tableName);
                }
            );
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * El "Alter Table" de SQLyog; al guardar, el arbol se recarga como estaba con la tabla (quiza renombrada) elegida.
     */
    void openTableEditor(TreeItem<Object> tableItem, ExplorerNode explorerNode) {
        try {
            TableEditorDialogController.open(
                tree.treeView == null ? null : tree.treeView.getScene().getWindow(), tree.connectionUuid, tree.sessionKey, explorerNode.databaseName(), explorerNode.name(),
                tableName -> {
                    tree.setStatus(__("Tabla guardada: {0}", tableName));
                    treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(tableItem), ExplorerNodeTypeEnum.TABLE, tableName);
                }
            );
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * El "Create Database" de SQLyog; al crearla se recargan las BD de la conexion.
     */
    void createDatabase(String connectionName) {
        try {
            CreateDatabaseDialogController.open(
                tree.treeView == null ? null : tree.treeView.getScene().getWindow(), tree.connectionUuid, tree.sessionKey, connectionName,
                databaseName -> {
                    tree.setStatus(__("BD creada: {0}", databaseName));
                    treeLoader.loadDatabases();
                }
            );
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * El "Alter Database" de SQLyog; al guardar se recarga la BD como estaba.
     */
    void openDatabaseEditor(TreeItem<Object> databaseItem, ExplorerNode explorerNode) {
        try {
            DatabaseEditorDialogController.open(
                tree.treeView == null ? null : tree.treeView.getScene().getWindow(), tree.connectionUuid, tree.sessionKey, explorerNode.databaseName(),
                databaseName -> {
                    tree.setStatus(__("BD guardada: {0}", databaseName));
                    treeLoader.reloadKeepingView(databaseItem, ExplorerNodeTypeEnum.DATABASE, "");
                }
            );
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * Pide el nombre de la copia (con &lt;tabla&gt;_copy_&lt;ymdhis&gt; ya escrito) hasta que sea valido o se cancele; al
     * acabar recarga la BD y deja el arbol como estaba (lo desplegado y la primera fila visible) con la copia elegida.
     */
    void duplicateTable(TreeItem<Object> tableItem, ExplorerNode explorerNode) {
        String defaultName = TableDuplicateSqlBuilder.getInstance(tree.dbEngine).getCopyTableName(explorerNode.name(), DateTimer.getInstance().getNowDt());
        String copyTableName = nameDialogController.askTableName(__("Duplicar tabla"), __("Nombre de la copia de {0}", explorerNode.name()), defaultName);
        if (copyTableName == null) return;
        DuplicateTableDto duplicateTableDto = DuplicateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "tableName", explorerNode.name(),
            "copyTableName", copyTableName
        ));
        tree.setStatus(__("Duplicando {0}...", explorerNode.name()));
        runInBackground(
            () -> DuplicateTableService.getInstance().invoke(duplicateTableDto).getCopyTableName(),
            createdTableName -> {
                tree.setStatus(__("Tabla duplicada: {0}", createdTableName));
                treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(tableItem), ExplorerNodeTypeEnum.TABLE, createdTableName);
            },
            throwable -> {
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "duplicate-table"
        );
    }

    /**
     * F2 sobre una tabla: pide el nombre nuevo (con el actual escrito) y la renombra; en produccion (428) se confirma
     * antes. Al acabar recarga la BD como estaba, con la tabla renombrada elegida.
     */
    void renameTable(TreeItem<Object> tableItem, ExplorerNode explorerNode, boolean isConfirmed) {
        renameTable(tableItem, explorerNode, nameDialogController.askTableName(__("Cambiar nombre"), __("Nombre nuevo de {0}", explorerNode.name()), explorerNode.name()), isConfirmed);
    }

    private void renameTable(TreeItem<Object> tableItem, ExplorerNode explorerNode, String newTableName, boolean isConfirmed) {
        if (newTableName == null || newTableName.equals(explorerNode.name())) return;
        RenameTableDto renameTableDto = RenameTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "tableName", explorerNode.name(),
            "newTableName", newTableName,
            "isConfirmed", isConfirmed
        ));
        tree.setStatus(__("Renombrando {0}...", explorerNode.name()));
        runInBackground(
            () -> RenameTableService.getInstance().invoke(renameTableDto).getNewTableName(),
            renamedTableName -> {
                tree.setStatus(__("Tabla renombrada: {0} -> {1}", explorerNode.name(), renamedTableName));
                treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(tableItem), ExplorerNodeTypeEnum.TABLE, renamedTableName);
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    tree.setStatus("");
                    if (isDeleteConfirmed(throwable.getMessage())) renameTable(tableItem, explorerNode, newTableName, true);
                    return;
                }
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "rename-table"
        );
    }

    /**
     * F2 sobre una columna: el nombre nuevo, sin tocar su tipo; en produccion (428) se confirma antes. Al acabar
     * recarga la BD como estaba (sus columnas incluidas).
     */
    void renameColumn(TreeItem<Object> columnItem, ExplorerNode explorerNode, String newColumnName, boolean isConfirmed) {
        ExplorerNode tableNode = columnItem.getParent() == null ? null : ExplorerNode.from(columnItem.getParent());
        if (tableNode == null) return;
        String askedName = newColumnName != null ? newColumnName : nameDialogController.askName(
            __("Cambiar nombre"), __("Nombre nuevo de {0}.{1}", tableNode.name(), explorerNode.name()), explorerNode.name(),
            TableNameValidator.getInstance(tree.dbEngine)::isValidColumn, ExplorerMessageEnum.INVALID_COLUMN_NAME_X
        );
        if (askedName == null || askedName.equals(explorerNode.name())) return;
        RenameTableColumnDto renameTableColumnDto = RenameTableColumnDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "tableName", tableNode.name(),
            "columnName", explorerNode.name(),
            "newColumnName", askedName,
            "isConfirmed", isConfirmed
        ));
        tree.setStatus(__("Renombrando {0}...", explorerNode.name()));
        runInBackground(
            () -> RenameTableColumnService.getInstance().invoke(renameTableColumnDto),
            renameTableColumnResultDto -> {
                tree.setStatus(__("Columna renombrada: {0} -> {1}", explorerNode.name(), askedName));
                treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(columnItem), ExplorerNodeTypeEnum.TABLE, tableNode.name());
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    tree.setStatus("");
                    if (isDeleteConfirmed(throwable.getMessage())) renameColumn(columnItem, explorerNode, askedName, true);
                    return;
                }
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "rename-column"
        );
    }

    /**
     * Siempre se pregunta con No por defecto; en una conexion de produccion (428 del servicio) ademas hay que escribir
     * el nombre de la tabla. Al acabar recarga la BD y deja el arbol como estaba.
     */
    void dropTable(TreeItem<Object> tableItem, ExplorerNode explorerNode) {
        if (!isDeleteConfirmed(__("¿Eliminar la tabla {0} de {1}? Se borran también sus datos y no se puede deshacer.", explorerNode.name(), explorerNode.databaseName()))) {
            return;
        }
        runDropTable(tableItem, explorerNode, false);
    }

    private void runDropTable(TreeItem<Object> tableItem, ExplorerNode explorerNode, boolean isConfirmed) {
        DropTableDto dropTableDto = DropTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "tableName", explorerNode.name(),
            "isConfirmed", isConfirmed
        ));
        tree.setStatus(__("Eliminando {0}...", explorerNode.name()));
        runInBackground(
            () -> DropTableService.getInstance().invoke(dropTableDto),
            dropTableResultDto -> {
                tree.setStatus(__("Tabla eliminada: {0}", explorerNode.name()));
                treeLoader.reloadKeepingView(treeLoader.getDatabaseItem(tableItem), ExplorerNodeTypeEnum.TABLE, "");
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    tree.setStatus("");
                    if (nameDialogController.isNameTyped(__("Eliminar tabla..."), throwable.getMessage(), explorerNode.name())) runDropTable(tableItem, explorerNode, true);
                    return;
                }
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "drop-table"
        );
    }

    /**
     * "Eliminar BD": siempre hay que escribir su nombre; en produccion (428 del servicio) otra vez, con el aviso. Al acabar
     * recarga las BD; si era la activa, se queda sin BD activa.
     */
    void dropDatabase(ExplorerNode explorerNode) {
        String warning = __("Se elimina la BD {0} con todas sus tablas, vistas, rutinas y datos. No se puede deshacer.", explorerNode.databaseName());
        if (!nameDialogController.isNameTyped(__("Eliminar BD..."), warning, explorerNode.databaseName())) return;
        runDropDatabase(explorerNode, false);
    }

    private void runDropDatabase(ExplorerNode explorerNode, boolean isConfirmed) {
        DropDatabaseDto dropDatabaseDto = DropDatabaseDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "isConfirmed", isConfirmed
        ));
        tree.setStatus(__("Eliminando {0}...", explorerNode.databaseName()));
        runInBackground(
            () -> DropDatabaseService.getInstance().invoke(dropDatabaseDto),
            dropDatabaseResultDto -> {
                tree.setStatus(__("BD eliminada: {0}", explorerNode.databaseName()));
                if (explorerNode.databaseName().equals(tree.activeDatabaseSupplier.get())) tree.onUseDatabase.accept("");
                treeLoader.loadDatabases();
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    tree.setStatus("");
                    if (nameDialogController.isNameTyped(__("Eliminar BD..."), throwable.getMessage(), explorerNode.databaseName())) runDropDatabase(explorerNode, true);
                    return;
                }
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "drop-database"
        );
    }

    /**
     * "Renombrar BD... (F2)": MySQL/MariaDB por su dialogo (volcado y carga, dbcopy); PostgreSQL (el esquema) y SQL
     * Server en el sitio, pidiendo el nombre nuevo; en produccion (428) se confirma antes. Al acabar recarga las BD; si
     * era la activa, pasa a serlo la nueva.
     */
    void renameDatabase(ExplorerNode explorerNode) {
        if (SqlDialect.MYSQL.equals(tree.dbEngine)) {
            tree.onRenameDatabase.accept(explorerNode.databaseName());
            return;
        }
        DatabaseRenameSqlBuilder databaseRenameSqlBuilder = DatabaseRenameSqlBuilder.getInstance(tree.dbEngine);
        if (!databaseRenameSqlBuilder.isSupported()) return;
        String newDatabaseName = nameDialogController.askName(
            __("Renombrar BD..."), __("Nombre nuevo de {0}", explorerNode.databaseName()), explorerNode.databaseName(),
            databaseRenameSqlBuilder::isValidName, ExplorerMessageEnum.INVALID_DATABASE_NAME_X
        );
        if (newDatabaseName == null || newDatabaseName.equals(explorerNode.databaseName())) return;
        runRenameDatabase(explorerNode, newDatabaseName, false);
    }

    private void runRenameDatabase(ExplorerNode explorerNode, String newDatabaseName, boolean isConfirmed) {
        AlterDatabaseNameDto alterDatabaseNameDto = AlterDatabaseNameDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "newDatabaseName", newDatabaseName,
            "isConfirmed", isConfirmed
        ));
        tree.setStatus(__("Renombrando {0}...", explorerNode.databaseName()));
        runInBackground(
            () -> AlterDatabaseNameService.getInstance().invoke(alterDatabaseNameDto),
            alterDatabaseNameResultDto -> {
                tree.setStatus(__("BD renombrada: {0} -> {1}", explorerNode.databaseName(), newDatabaseName));
                if (explorerNode.databaseName().equals(tree.activeDatabaseSupplier.get())) tree.onUseDatabase.accept(newDatabaseName);
                treeLoader.loadDatabases();
            },
            throwable -> {
                if (isPreconditionRequired(throwable)) {
                    tree.setStatus("");
                    if (isDeleteConfirmed(throwable.getMessage())) runRenameDatabase(explorerNode, newDatabaseName, true);
                    return;
                }
                tree.setStatus(getErrorMessage(throwable));
                showError(throwable);
            },
            "rename-database"
        );
    }

    /**
     * SELECT con las columnas de la tabla una por linea, como SQLyog; si no se pueden leer, SELECT *.
     */
    void executeColumnsSelect(ExplorerNode explorerNode) {
        ListTableColumnsDto listTableColumnsDto = ListTableColumnsDto.fromPrimitives(Primitives.of(
            "connectionUuid", tree.connectionUuid,
            "sessionKey", tree.sessionKey,
            "databaseName", explorerNode.databaseName(),
            "tableName", explorerNode.name()
        ));
        TableSelectSqlBuilder tableSelectSqlBuilder = TableSelectSqlBuilder.getInstance(tree.dbEngine);
        runInBackground(
            () -> ListTableColumnsService.getInstance().invoke(listTableColumnsDto).getColumns(),
            columns -> {
                List<String> columnNames = new ArrayList<>();
                for (Map<String, Object> column : columns) columnNames.add(getTrimmedString(column.get(ExplorerKeyEnum.COLUMN_NAME)));
                tree.onExecuteInNewTab.accept(tableSelectSqlBuilder.getSelectSql(explorerNode.databaseName(), explorerNode.name(), columnNames, SELECT_LIMIT));
            },
            throwable -> tree.onExecuteInNewTab.accept(tableSelectSqlBuilder.getSelectSql(explorerNode.databaseName(), explorerNode.name(), List.of(), SELECT_LIMIT)),
            "select-columns"
        );
    }
}
