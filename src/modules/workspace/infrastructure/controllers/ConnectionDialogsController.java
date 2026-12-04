package modules.workspace.infrastructure.controllers;

import java.util.List;

import modules.shared.infrastructure.controllers.AbstractFxController;

import modules.query.infrastructure.controllers.ExecuteSqlFileDialogController;

import modules.dbcopy.infrastructure.controllers.CopyDatabaseDialogController;
import modules.dbcopy.infrastructure.controllers.RenameDatabaseDialogController;
import modules.dbcopy.infrastructure.controllers.SqlDumpDialogController;

/**
 * Los dialogos que abre la pestaña de conexion (ConnectionTabController) sobre una BD o tabla: copiar y duplicar BD,
 * volcado SQL, renombrar BD y ejecutar un fichero SQL. Al acabar, lo que cambia el arbol lo recarga.
 */
final class ConnectionDialogsController extends AbstractFxController {

    private final ConnectionTabController connectionTab;

    ConnectionDialogsController(ConnectionTabController connectionTab) {
        this.connectionTab = connectionTab;
    }

    /**
     * Feature 29: el dialogo de copia de la BD (tableNames vacio) o de unas tablas a otra BD u otro servidor.
     */
    void openCopyDialog(String databaseName, List<String> tableNames) {
        try {
            CopyDatabaseDialogController.open(connectionTab.queryTabPane.getScene().getWindow(), connectionTab.connectionUuid, databaseName, tableNames, connectionTab.openConnectionUuidsSupplier.get());
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * "Duplicar BD": el dialogo de copia hacia esta misma conexion; al acabar se recargan las BD del arbol.
     */
    void openDuplicateDatabaseDialog(String databaseName) {
        try {
            CopyDatabaseDialogController.openDuplicate(connectionTab.queryTabPane.getScene().getWindow(), connectionTab.connectionUuid, databaseName, () -> {
                connectionTab.schemaCache.clear();
                connectionTab.explorerTreeController.loadDatabases();
            });
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * El "SQL Dump" de SQLyog sobre una BD de esta conexion (MySQL/MariaDB).
     */
    void openSqlDumpDialog(String databaseName) {
        try {
            SqlDumpDialogController.open(connectionTab.queryTabPane.getScene().getWindow(), connectionTab.connectionUuid, databaseName);
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * "Renombrar BD" (MySQL): al acabar se recargan las BD del arbol y, si la renombrada era la activa, pasa a serlo la
     * nueva.
     */
    void openRenameDatabaseDialog(String databaseName) {
        try {
            RenameDatabaseDialogController.open(connectionTab.queryTabPane.getScene().getWindow(), connectionTab.connectionUuid, databaseName, (oldName, newName) -> {
                if (oldName.equals(connectionTab.activeDatabase)) connectionTab.setActiveDatabase(newName);
                connectionTab.schemaCache.clear();
                connectionTab.explorerTreeController.loadDatabases();
            });
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * "Execute Query(s) From A File" de SQLyog en una BD de esta conexion (cualquier motor SQL).
     */
    void openExecuteSqlFileDialog(String databaseName) {
        try {
            ExecuteSqlFileDialogController.open(connectionTab.queryTabPane.getScene().getWindow(), connectionTab.connectionUuid, databaseName);
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }
}
