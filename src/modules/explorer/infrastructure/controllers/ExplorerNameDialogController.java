package modules.explorer.infrastructure.controllers;

import java.util.function.Predicate;

import javafx.scene.control.TextInputDialog;

import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.TableNameValidator;

/**
 * Los dialogos que piden un nombre en el arbol de objetos (ExplorerTreeController): el nombre nuevo (validado) y el
 * nombre exacto para confirmar lo que no se puede deshacer.
 */
final class ExplorerNameDialogController extends AbstractFxController {

    private final ExplorerTreeController tree;

    ExplorerNameDialogController(ExplorerTreeController tree) {
        this.tree = tree;
    }

    /**
     * Solo se sigue si se escribe el nombre exacto (de la tabla o de la BD).
     */
    boolean isNameTyped(String title, String warning, String name) {
        TextInputDialog nameDialog = new TextInputDialog();
        ThemeComponent.getInstance().applyTo(nameDialog);
        nameDialog.setTitle(title);
        nameDialog.setHeaderText(warning);
        nameDialog.setContentText(__("Escribe {0} para confirmar", name));
        if (tree.treeView != null) nameDialog.initOwner(tree.treeView.getScene().getWindow());
        return nameDialog.showAndWait().map(String::trim).filter(name::equals).isPresent();
    }
    /**
     * Un nombre de tabla: solo letras, digitos y _ (TableNameValidator); si no lo es, avisa y vuelve a preguntar con lo
     * escrito. null si se cancela.
     */
    String askTableName(String title, String message, String initialName) {
        return askName(title, message, initialName, TableNameValidator.getInstance(tree.dbEngine)::isValid, ExplorerMessageEnum.INVALID_TABLE_NAME_X);
    }

    /**
     * Pide un nombre hasta que sea valido o se cancele (null).
     */
    String askName(String title, String message, String initialName, Predicate<String> isValidName, String invalidMessage) {
        String proposedName = initialName;
        while (true) {
            TextInputDialog nameDialog = new TextInputDialog(proposedName);
            ThemeComponent.getInstance().applyTo(nameDialog);
            nameDialog.setTitle(title);
            nameDialog.setHeaderText(null);
            nameDialog.setContentText(message);
            if (tree.treeView != null) nameDialog.initOwner(tree.treeView.getScene().getWindow());
            String name = nameDialog.showAndWait().map(String::trim).orElse(null);
            if (name == null || name.isEmpty()) return null;
            if (isValidName.test(name)) return name;
            showErrorMessage(__(invalidMessage, name));
            proposedName = name;
        }
    }
}
