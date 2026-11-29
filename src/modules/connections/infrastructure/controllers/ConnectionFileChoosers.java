package modules.connections.infrastructure.controllers;

import java.io.File;

import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import static core.config.Global.__;

/**
 * Los selectores de fichero del dialogo de conexion (ConnectionDialogController): el .sqlite de SQLite, la carpeta de
 * "Ficheros" y la clave privada SSH. Cada uno empieza donde esta lo escrito; null si se cancela.
 */
final class ConnectionFileChoosers {

    String chooseSqliteFile(Window owner, String currentPath) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(__("Fichero SQLite"));
        fileChooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("SQLite", "*.sqlite", "*.sqlite3", "*.db", "*.db3"),
            new FileChooser.ExtensionFilter(__("Todos"), "*.*")
        );
        File currentFile = new File(currentPath.trim());
        if (currentFile.getParentFile() != null && currentFile.getParentFile().isDirectory()) fileChooser.setInitialDirectory(currentFile.getParentFile());
        File sqliteFile = fileChooser.showOpenDialog(owner);
        return sqliteFile == null ? null : sqliteFile.getAbsolutePath();
    }

    String chooseFilesFolder(Window owner, String currentPath) {
        DirectoryChooser directoryChooser = new DirectoryChooser();
        directoryChooser.setTitle(__("Carpeta con los CSV y JSON"));
        File currentFolder = new File(currentPath.trim());
        if (currentFolder.isDirectory()) directoryChooser.setInitialDirectory(currentFolder);
        File filesFolder = directoryChooser.showDialog(owner);
        return filesFolder == null ? null : filesFolder.getAbsolutePath();
    }

    String choosePrivateKey(Window owner) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(__("Clave privada SSH"));
        File sshDirectory = new File(System.getProperty("user.home"), ".ssh");
        if (sshDirectory.isDirectory()) fileChooser.setInitialDirectory(sshDirectory);
        File privateKeyFile = fileChooser.showOpenDialog(owner);
        return privateKeyFile == null ? null : privateKeyFile.getAbsolutePath();
    }
}
