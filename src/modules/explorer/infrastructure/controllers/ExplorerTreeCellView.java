package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;
import modules.shared.infrastructure.components.menus.MenuHeaderComponent;

import static core.config.Global.__;

import modules.explorer.domain.enums.DatabaseEnvironmentEnum;
import modules.explorer.domain.enums.ExplorerNodeTypeEnum;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.domain.services.DatabaseDropSqlBuilder;
import modules.explorer.domain.services.DatabaseEnvironmentResolver;
import modules.explorer.domain.services.ObjectDefinitionSqlBuilder;
import modules.explorer.domain.services.TableCreateSqlBuilder;

/**
 * Como se ve cada nodo del arbol de objetos (ExplorerTreeController): texto, icono, estilo (BD activa, de produccion,
 * de sistema) y su menu contextual, que llama a ExplorerTreeActionsController. El menu se rehace al pintar la celda
 * (td 8).
 */
final class ExplorerTreeCellView {

    private static final String STYLE_SYSTEM_DATABASE = "explorer-db-system";
    private static final List<String> NODE_STYLE_CLASSES = List.of(
        "explorer-database", "explorer-active-database", "explorer-folder", "explorer-loading", "explorer-error",
        "explorer-db-" + DatabaseEnvironmentEnum.PRODUCTION,
        "explorer-db-" + DatabaseEnvironmentEnum.DEVELOPMENT,
        "explorer-db-" + DatabaseEnvironmentEnum.LOCAL,
        STYLE_SYSTEM_DATABASE
    );

    private final ExplorerTreeController tree;
    private final ExplorerTreeActionsController treeActions;
    private final DatabaseEnvironmentResolver databaseEnvironmentResolver = DatabaseEnvironmentResolver.getInstance();

    ExplorerTreeCellView(ExplorerTreeController tree, ExplorerTreeActionsController treeActions) {
        this.tree = tree;
        this.treeActions = treeActions;
    }

    void updateCell(TreeCell<Object> treeCell, TreeItem<Object> treeItem) {
        if (tree.treeView == null) tree.treeView = treeCell.getTreeView();
        treeCell.getStyleClass().removeAll(NODE_STYLE_CLASSES);
        ExplorerNode explorerNode = ExplorerNode.from(treeItem);
        if (explorerNode == null) return;
        treeCell.setMnemonicParsing(false);
        treeCell.setText(explorerNode.label());
        treeCell.setGraphic(getNodeIcon(explorerNode));
        treeCell.setTooltip(null);
        switch (explorerNode.type()) {
            case ExplorerNodeTypeEnum.DATABASE -> {
                treeCell.getStyleClass().add("explorer-database");
                String environment = databaseEnvironmentResolver.getEnvironment(explorerNode.databaseName());
                if (!environment.isEmpty()) treeCell.getStyleClass().add("explorer-db-" + environment);
                if (SystemDatabaseDetector.getInstance(tree.dbEngine).isSystemDatabase(explorerNode.databaseName())) {
                    treeCell.getStyleClass().add(STYLE_SYSTEM_DATABASE);
                    treeCell.setTooltip(new Tooltip(__("BD de sistema del servidor: cuidado al escribir en ella")));
                }
                if (explorerNode.databaseName().equals(tree.activeDatabaseSupplier.get())) {
                    treeCell.getStyleClass().add("explorer-active-database");
                }
            }
            case ExplorerNodeTypeEnum.FOLDER -> treeCell.getStyleClass().add("explorer-folder");
            case ExplorerNodeTypeEnum.LOADING -> treeCell.getStyleClass().add("explorer-loading");
            case ExplorerNodeTypeEnum.ERROR -> {
                treeCell.getStyleClass().add("explorer-error");
                treeCell.setTooltip(new Tooltip(explorerNode.name()));
            }
            default -> {
            }
        }
        boolean isPlaceholder = ExplorerNodeTypeEnum.LOADING.equals(explorerNode.type()) || ExplorerNodeTypeEnum.ERROR.equals(explorerNode.type());
        treeCell.setContextMenu(isPlaceholder ? null : getNodeContextMenu(treeItem, explorerNode));
    }

    /**
     * "Crear tabla..." en el menu de la BD y en el de su carpeta Tablas, en cualquier motor SQL.
     */
    private void addCreateTableMenuItem(List<MenuItem> menuItems, TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        if (!TableCreateSqlBuilder.getInstance(tree.dbEngine).isSupported()) return;
        menuItems.add(getMenuItem(AppIconEnum.TABLE, __("Crear tabla..."), () -> treeActions.openNewTableEditor(treeItem, explorerNode)));
    }

    /**
     * El "Renombrar BD" de cada motor en el menu: activo donde se puede; en SQLite y en Ficheros, apagado y diciendo por
     * que (norma de paridad: no se quita sin mas).
     */
    private MenuItem getRenameDatabaseMenuItem(ExplorerNode explorerNode) {
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.EDIT, __("Renombrar BD (Ficheros: main es la carpeta de la conexión, su nombre es fijo)"));
        if (SqlDialect.SQLITE.equals(tree.dbEngine)) {
            return getDisabledMenuItem(AppIconEnum.EDIT, __("Renombrar BD (SQLite: el nombre main es fijo; el fichero se cambia en Editar conexión)"));
        }
        MenuItem renameMenuItem = getMenuItem(AppIconEnum.EDIT, __("Renombrar BD... (F2)"), () -> treeActions.renameDatabase(explorerNode));
        renameMenuItem.setDisable(SystemDatabaseDetector.getInstance(tree.dbEngine).isSystemDatabase(explorerNode.databaseName()));
        return renameMenuItem;
    }

    /**
     * "Crear BD...": activo en los motores que crean BDs; en SQLite y en Ficheros, apagado y diciendo por que.
     */
    private MenuItem getCreateDatabaseMenuItem() {
        if (tree.canCreateDatabase()) return getMenuItem(AppIconEnum.DATABASE_NEW, __("Crear BD..."), () -> tree.createDatabase(tree.getConnectionName()));
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.DATABASE_NEW, __("Crear BD (Ficheros: la BD es la carpeta; una tabla nueva, con CREATE TABLE)"));
        return getDisabledMenuItem(AppIconEnum.DATABASE_NEW, __("Crear BD (SQLite: cada BD es un fichero; crea otra conexión con su ruta)"));
    }

    /**
     * "Eliminar BD...": activo donde se puede (salvo las BD del sistema); en SQLite y en Ficheros, apagado y diciendo
     * por que.
     */
    private MenuItem getDropDatabaseMenuItem(ExplorerNode explorerNode) {
        if (DatabaseDropSqlBuilder.getInstance(tree.dbEngine).isSupported()) {
            MenuItem dropDatabaseMenuItem = getMenuItem(AppIconEnum.DELETE, __("Eliminar BD..."), () -> treeActions.dropDatabase(explorerNode));
            dropDatabaseMenuItem.setDisable(SystemDatabaseDetector.getInstance(tree.dbEngine).isSystemDatabase(explorerNode.databaseName()));
            return dropDatabaseMenuItem;
        }
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.DELETE, __("Eliminar BD (Ficheros: la BD es la carpeta; los ficheros se borran en el disco)"));
        return getDisabledMenuItem(AppIconEnum.DELETE, __("Eliminar BD (SQLite: main no se puede eliminar; se borra el fichero en el disco)"));
    }

    /**
     * "Duplicar BD": la copia en el mismo servidor con otro nombre. MySQL/MariaDB copia todo; el resto de motores, solo
     * las tablas (lo dice la opcion); en SQLite la copia es otro fichero junto al de la conexion. En Ficheros, apagado
     * y diciendo por que.
     */
    private MenuItem getDuplicateDatabaseMenuItem(ExplorerNode explorerNode) {
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.COPY, __("Duplicar BD (Ficheros: la BD es la carpeta; se copia en el disco)"));
        String menuLabel = switch (tree.dbEngine) {
            case SqlDialect.MYSQL -> __("Duplicar BD...");
            case SqlDialect.SQLITE -> __("Duplicar BD (solo tablas, a otro fichero .sqlite junto a este)...");
            default -> __("Duplicar BD (solo tablas)...");
        };
        return getMenuItem(AppIconEnum.COPY, menuLabel, () -> tree.onDuplicateDatabase.accept(explorerNode.databaseName()));
    }

    /**
     * "Alterar BD": cada motor con lo que deja cambiar (PostgreSQL y SQL Server, nunca sus BD de sistema); en SQLite y
     * en Ficheros, apagado y diciendo por que.
     */
    private MenuItem getAlterDatabaseMenuItem(TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.EDIT, __("Alterar BD (Ficheros: la BD es la carpeta de la conexión, no tiene opciones)"));
        DatabaseAlterSqlBuilder databaseAlterSqlBuilder = DatabaseAlterSqlBuilder.getInstance(tree.dbEngine);
        if (!databaseAlterSqlBuilder.isSupported()) {
            return getDisabledMenuItem(AppIconEnum.EDIT, __("Alterar BD (SQLite: la BD es un fichero, no tiene opciones que cambiar)"));
        }
        String menuLabel = switch (tree.dbEngine) {
            case SqlDialect.PGSQL -> __("Alterar BD (propietario, comentario...)");
            case SqlDialect.MSSQL -> __("Alterar BD (cotejamiento, solo lectura...)");
            default -> __("Alterar BD (juego de caracteres, solo lectura...)");
        };
        MenuItem alterDatabaseMenuItem = getMenuItem(AppIconEnum.EDIT, menuLabel, () -> treeActions.openDatabaseEditor(treeItem, explorerNode));
        alterDatabaseMenuItem.setDisable(!databaseAlterSqlBuilder.isAlterableDatabase(explorerNode.databaseName()));
        return alterDatabaseMenuItem;
    }

    /**
     * "Vaciar BD...": en cualquier motor SQL (salvo las BD del sistema); en Ficheros, apagado y diciendo por que (sus
     * tablas son los ficheros de la carpeta).
     */
    private MenuItem getEmptyDatabaseMenuItem(TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        if (tree.isFilesConnection) return getDisabledMenuItem(AppIconEnum.DISCARD, __("Vaciar BD (Ficheros: las tablas son los ficheros de la carpeta; se borran en el disco)"));
        MenuItem emptyDatabaseMenuItem = getMenuItem(AppIconEnum.DISCARD, __("Vaciar BD (eliminar todas sus tablas y vistas)..."), () -> treeActions.emptyDatabase(treeItem, explorerNode));
        emptyDatabaseMenuItem.setDisable(SystemDatabaseDetector.getInstance(tree.dbEngine).isSystemDatabase(explorerNode.databaseName()));
        return emptyDatabaseMenuItem;
    }

    private MenuItem getDisabledMenuItem(String icon, String text) {
        MenuItem menuItem = getMenuItem(icon, text, () -> { });
        menuItem.setDisable(true);
        return menuItem;
    }

    private ContextMenu getNodeContextMenu(TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        List<MenuItem> menuItems = new ArrayList<>();
        // lo que depende de cuantas tablas hay elegidas se decide al abrir el menu: se monta al pintar la celda (td 8)
        List<Runnable> onMenuShowing = new ArrayList<>();
        switch (explorerNode.type()) {
            case ExplorerNodeTypeEnum.DATABASE -> addDatabaseMenuItems(menuItems, onMenuShowing, treeItem, explorerNode);
            case ExplorerNodeTypeEnum.FOLDER -> {
                if (ExplorerNodeTypeEnum.TABLE.equals(explorerNode.childType())) {
                    addTablesFolderMenuItems(menuItems, onMenuShowing, treeItem, explorerNode);
                }
            }
            case ExplorerNodeTypeEnum.TABLE -> addTableMenuItems(menuItems, onMenuShowing, treeItem, explorerNode);
            case ExplorerNodeTypeEnum.VIEW -> {
                menuItems.add(getShowDataMenuItem(explorerNode));
                menuItems.add(getSelectMenuItem(explorerNode));
                menuItems.add(getInfoMenuItem(explorerNode));
                menuItems.add(getInsertNameMenuItem(explorerNode));
                addDefinitionMenuItem(menuItems, explorerNode);
            }
            case ExplorerNodeTypeEnum.PROCEDURE, ExplorerNodeTypeEnum.FUNCTION, ExplorerNodeTypeEnum.TRIGGER -> addDefinitionMenuItem(menuItems, explorerNode);
            case ExplorerNodeTypeEnum.COLUMN -> {
                menuItems.add(getInsertNameMenuItem(explorerNode));
                menuItems.add(getMenuItem(AppIconEnum.EDIT, __("Cambiar nombre... (F2)"), () -> treeActions.renameColumn(treeItem, explorerNode, null, false)));
            }
            default -> {
            }
        }
        if (!isBlocksMenuNode(explorerNode)) addCommonMenuItems(menuItems, treeItem, explorerNode);
        ContextMenu contextMenu = new ContextMenu(menuItems.toArray(MenuItem[]::new));
        contextMenu.setOnShowing(windowEvent -> onMenuShowing.forEach(Runnable::run));
        return contextMenu;
    }

    /**
     * El menu de una BD, en bloques de la accion menos invasiva a la mas invasiva, con el titulo "Base de datos" arriba
     * y la seccion "Tablas" al final. No lleva la cola comun (addCommonMenuItems): su "Copiar nombre" y su
     * "Refrescar (F5)" ya van en los bloques.
     */
    private void addDatabaseMenuItems(List<MenuItem> menuItems, List<Runnable> onMenuShowing, TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        menuItems.add(MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Base de datos")));
        menuItems.add(getRefreshMenuItem(treeItem));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getMenuItem(AppIconEnum.DATABASE, __("Usar esta BD"), () -> tree.onUseDatabase.accept(explorerNode.databaseName())));
        menuItems.add(getCopyNameMenuItem(explorerNode));
        addDefinitionMenuItem(menuItems, explorerNode);
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getRenameDatabaseMenuItem(explorerNode));
        menuItems.add(getAlterDatabaseMenuItem(treeItem, explorerNode));
        menuItems.add(getDuplicateDatabaseMenuItem(explorerNode));
        // copiar entre motores: el origen puede ser cualquier motor SQL (MySQL a MySQL copia todo; el resto, tablas)
        menuItems.add(getMenuItem(AppIconEnum.COPY, __("Copiar BD a otro servidor/BD..."), () -> tree.onCopyToOtherDatabase.accept(explorerNode.databaseName(), List.of())));
        menuItems.add(getCreateDatabaseMenuItem());
        menuItems.add(new SeparatorMenuItem());
        if (SqlDialect.MYSQL.equals(tree.dbEngine)) {
            menuItems.add(getMenuItem(AppIconEnum.DATABASE_EXPORT, __("Volcado SQL (exportar a .sql)..."), () -> tree.onExportSqlDump.accept(explorerNode.databaseName())));
        }
        menuItems.add(getMenuItem(AppIconEnum.DATABASE_IMPORT, __("Ejecutar fichero SQL..."), () -> tree.onExecuteSqlFile.accept(explorerNode.databaseName())));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getEmptyDatabaseMenuItem(treeItem, explorerNode));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getDropDatabaseMenuItem(explorerNode));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Tablas")));
        menuItems.add(getRefreshMenuItem(treeItem));
        addCreateTableMenuItem(menuItems, treeItem, explorerNode);
        // las tablas que se ven en la carpeta de tablas de la BD; se decide al abrir el menu y al disparar
        MenuItem copyTablesMenuItem = getMenuItem(AppIconEnum.COPY, __("Copiar tablas a otro servidor/BD..."), () -> copyDatabaseTables(treeItem, explorerNode));
        onMenuShowing.add(() -> copyTablesMenuItem.setDisable(tree.getDatabaseTableNames(treeItem).isEmpty()));
        menuItems.add(copyTablesMenuItem);
    }

    /**
     * "Copiar tablas a otro servidor/BD..." desde la BD. Sin tablas a la vista no hace nada: la lista vacia
     * significaria copiar la BD entera.
     */
    private void copyDatabaseTables(TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        copyTables(explorerNode, tree.getDatabaseTableNames(treeItem));
    }

    private void copyTables(ExplorerNode explorerNode, List<String> tableNames) {
        if (tableNames.isEmpty()) return;
        tree.onCopyToOtherDatabase.accept(explorerNode.databaseName(), tableNames);
    }

    /**
     * El menu de la carpeta "Tablas": el titulo, "Refrescar (F5)" y, tras un separador, lo que se hace con las tablas.
     * No lleva la cola comun (addCommonMenuItems).
     */
    private void addTablesFolderMenuItems(List<MenuItem> menuItems, List<Runnable> onMenuShowing, TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        menuItems.add(MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Tablas")));
        menuItems.add(getRefreshMenuItem(treeItem));
        menuItems.add(new SeparatorMenuItem());
        addCreateTableMenuItem(menuItems, treeItem, explorerNode);
        // las tablas que se ven en la carpeta (con el filtro de objetos, solo las que lo pasan)
        MenuItem copyTablesMenuItem = getMenuItem(
            AppIconEnum.COPY, __("Copiar tablas a otro servidor/BD..."), () -> copyTables(explorerNode, tree.getTableNames(treeItem.getChildren()))
        );
        onMenuShowing.add(() -> copyTablesMenuItem.setDisable(tree.getTableNames(treeItem.getChildren()).isEmpty()));
        menuItems.add(copyTablesMenuItem);
    }

    /**
     * El menu de una tabla, en bloques de la accion menos invasiva a la mas invasiva, con el titulo "Tabla" arriba.
     * No lleva la cola comun (addCommonMenuItems): su "Copiar nombre" y su "Refrescar (F5)" ya van en los bloques.
     */
    private void addTableMenuItems(List<MenuItem> menuItems, List<Runnable> onMenuShowing, TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        menuItems.add(MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Tabla")));
        menuItems.add(getRefreshMenuItem(treeItem));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getShowDataMenuItem(explorerNode));
        menuItems.add(getSelectMenuItem(explorerNode));
        menuItems.add(getInsertNameMenuItem(explorerNode));
        menuItems.add(getCopyNameMenuItem(explorerNode));
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getInfoMenuItem(explorerNode));
        addDefinitionMenuItem(menuItems, explorerNode);
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getMenuItem(AppIconEnum.EDIT, __("Cambiar nombre... (F2)"), () -> treeActions.renameTable(treeItem, explorerNode, false)));
        if (SqlDialect.MYSQL.equals(tree.dbEngine)) {
            menuItems.add(getMenuItem(AppIconEnum.EDIT, __("Editar tabla (columnas, índices...)"), () -> treeActions.openTableEditor(treeItem, explorerNode)));
        }
        menuItems.add(getMenuItem(AppIconEnum.COPY, __("Duplicar tabla"), () -> treeActions.duplicateTable(treeItem, explorerNode)));
        MenuItem copyMenuItem = getMenuItem(
            AppIconEnum.COPY, __("Copiar tabla a otro servidor/BD..."), () -> tree.onCopyToOtherDatabase.accept(explorerNode.databaseName(), tree.getTableNames(tree.getSelectedTableItems(treeItem)))
        );
        onMenuShowing.add(() -> {
            int selectedTables = tree.getSelectedTableItems(treeItem).size();
            copyMenuItem.setText(selectedTables > 1 ? __("Copiar las {0} tablas seleccionadas a otro servidor/BD...", selectedTables) : __("Copiar tabla a otro servidor/BD..."));
        });
        menuItems.add(copyMenuItem);
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getMenuItem(AppIconEnum.DISCARD, __("Vaciar tabla (TRUNCATE)..."), () -> treeActions.truncateTable(explorerNode)));
        menuItems.add(new SeparatorMenuItem());
        MenuItem dropMenuItem = getMenuItem(AppIconEnum.DELETE, __("Eliminar tabla... (Supr)"), () -> treeActions.dropTables(tree.getSelectedTableItems(treeItem)));
        onMenuShowing.add(() -> {
            int selectedTables = tree.getSelectedTableItems(treeItem).size();
            dropMenuItem.setText(selectedTables > 1 ? __("Eliminar las {0} tablas seleccionadas... (Supr)", selectedTables) : __("Eliminar tabla... (Supr)"));
        });
        menuItems.add(dropMenuItem);
    }

    /**
     * La cola comun de los nodos sin menu por bloques (ver isBlocksMenuNode): "Copiar nombre" (no en carpetas),
     * separador y "Refrescar (F5)".
     */
    private void addCommonMenuItems(List<MenuItem> menuItems, TreeItem<Object> treeItem, ExplorerNode explorerNode) {
        if (!ExplorerNodeTypeEnum.FOLDER.equals(explorerNode.type())) {
            menuItems.add(getCopyNameMenuItem(explorerNode));
        }
        menuItems.add(new SeparatorMenuItem());
        menuItems.add(getRefreshMenuItem(treeItem));
    }

    /**
     * Si el menu del nodo va por bloques con cabecera (tabla, BD y carpeta "Tablas"): esos no llevan la cola comun.
     */
    private boolean isBlocksMenuNode(ExplorerNode explorerNode) {
        if (ExplorerNodeTypeEnum.TABLE.equals(explorerNode.type())) return true;
        if (ExplorerNodeTypeEnum.DATABASE.equals(explorerNode.type())) return true;
        return ExplorerNodeTypeEnum.FOLDER.equals(explorerNode.type()) && ExplorerNodeTypeEnum.TABLE.equals(explorerNode.childType());
    }

    /**
     * "SHOW CREATE ..." en MySQL, "Ver definición" en PostgreSQL y SQLite; nada si el motor no la da (la tabla de
     * PostgreSQL: su DDL esta en Info).
     */
    private void addDefinitionMenuItem(List<MenuItem> menuItems, ExplorerNode explorerNode) {
        ObjectDefinitionSqlBuilder objectDefinitionSqlBuilder = ObjectDefinitionSqlBuilder.getInstance(tree.dbEngine);
        String definitionSql = objectDefinitionSqlBuilder.getDefinitionSql(explorerNode.type(), explorerNode.databaseName(), explorerNode.name());
        if (definitionSql.isEmpty()) return;
        String showCreateLabel = objectDefinitionSqlBuilder.getShowCreateLabel(explorerNode.type());
        String menuLabel = showCreateLabel.isEmpty() ? __("Ver definición") : showCreateLabel;
        menuItems.add(getMenuItem(AppIconEnum.QUERY, menuLabel, () -> tree.onExecuteInNewTab.accept(definitionSql)));
    }

    private MenuItem getRefreshMenuItem(TreeItem<Object> treeItem) {
        return getMenuItem(AppIconEnum.REFRESH, __("Refrescar (F5)"), () -> tree.refresh(treeItem));
    }

    private MenuItem getCopyNameMenuItem(ExplorerNode explorerNode) {
        return getMenuItem(AppIconEnum.COPY, __("Copiar nombre"), () -> copyToClipboard(explorerNode.name()));
    }

    private MenuItem getShowDataMenuItem(ExplorerNode explorerNode) {
        return getMenuItem(AppIconEnum.TABLE, __("Ver datos (F11)"), () -> tree.onShowTableData.accept(explorerNode.databaseName(), explorerNode.name()));
    }

    private MenuItem getSelectMenuItem(ExplorerNode explorerNode) {
        return getMenuItem(AppIconEnum.EXECUTE, __("SELECT en pestaña nueva"), () -> treeActions.executeColumnsSelect(explorerNode));
    }

    private MenuItem getInfoMenuItem(ExplorerNode explorerNode) {
        return getMenuItem(AppIconEnum.INFO, __("Info: DDL, índices y tamaño"), () -> tree.onShowTableInfo.accept(explorerNode.databaseName(), explorerNode.name()));
    }

    private MenuItem getInsertNameMenuItem(ExplorerNode explorerNode) {
        return getMenuItem(AppIconEnum.PASTE, __("Insertar nombre en el editor"), () -> tree.onInsertText.accept(tree.getQuotedIdentifier(explorerNode.name())));
    }

    private MenuItem getMenuItem(String iconName, String text, Runnable action) {
        MenuItem menuItem = new MenuItem(text, AppIcon.of(iconName));
        menuItem.setMnemonicParsing(false);
        menuItem.setOnAction(actionEvent -> action.run());
        return menuItem;
    }

    /**
     * El icono de cada nodo: cilindro para BD, rejilla para tabla o vista, llave para la columna PK...
     */
    private AppIcon getNodeIcon(ExplorerNode explorerNode) {
        return switch (explorerNode.type()) {
            case ExplorerNodeTypeEnum.DATABASE -> AppIcon.of(AppIconEnum.DATABASE);
            case ExplorerNodeTypeEnum.FOLDER -> AppIcon.of(AppIconEnum.FOLDER);
            case ExplorerNodeTypeEnum.TABLE -> AppIcon.of(AppIconEnum.TABLE);
            case ExplorerNodeTypeEnum.VIEW -> AppIcon.of(AppIconEnum.VIEW);
            case ExplorerNodeTypeEnum.PROCEDURE -> AppIcon.of(AppIconEnum.PROCEDURE);
            case ExplorerNodeTypeEnum.FUNCTION -> AppIcon.of(AppIconEnum.FUNCTION);
            case ExplorerNodeTypeEnum.TRIGGER -> AppIcon.of(AppIconEnum.TRIGGER);
            case ExplorerNodeTypeEnum.COLUMN -> AppIcon.of(explorerNode.isPrimaryKey() ? AppIconEnum.KEY : AppIconEnum.COLUMN);
            case ExplorerNodeTypeEnum.ERROR -> AppIcon.of(AppIconEnum.ERROR);
            default -> null;
        };
    }

    private void copyToClipboard(String text) {
        ClipboardContent clipboardContent = new ClipboardContent();
        clipboardContent.putString(text);
        Clipboard.getSystemClipboard().setContent(clipboardContent);
    }
}
