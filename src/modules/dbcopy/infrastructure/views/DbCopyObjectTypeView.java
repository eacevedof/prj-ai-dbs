package modules.dbcopy.infrastructure.views;

import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;

import static core.config.Global.__;

import modules.dbcopy.domain.enums.DbCopyObjectTypeEnum;

/**
 * Como se ve cada tipo de objeto (DbCopyObjectTypeEnum) en los dialogos de copiar BD y de volcado SQL: la carpeta del
 * arbol ("Vistas"), el nombre en el resumen ("vista") y su icono. Un solo sitio para los dos dialogos.
 */
public final class DbCopyObjectTypeView {

    private DbCopyObjectTypeView() {
    }

    public static DbCopyObjectTypeView getInstance() {
        return new DbCopyObjectTypeView();
    }

    public String getFolderLabel(String objectType) {
        return switch (objectType) {
            case DbCopyObjectTypeEnum.VIEW -> __("Vistas");
            case DbCopyObjectTypeEnum.PROCEDURE -> __("Procedimientos");
            case DbCopyObjectTypeEnum.FUNCTION -> __("Funciones");
            case DbCopyObjectTypeEnum.TRIGGER -> __("Triggers");
            case DbCopyObjectTypeEnum.EVENT -> __("Eventos");
            default -> __("Tablas");
        };
    }

    public String getTypeName(String objectType) {
        return switch (objectType) {
            case DbCopyObjectTypeEnum.VIEW -> __("vista");
            case DbCopyObjectTypeEnum.PROCEDURE -> __("procedimiento");
            case DbCopyObjectTypeEnum.FUNCTION -> __("función");
            case DbCopyObjectTypeEnum.TRIGGER -> __("trigger");
            case DbCopyObjectTypeEnum.EVENT -> __("evento");
            default -> __("tabla");
        };
    }

    public AppIcon getTypeIcon(String objectType) {
        return AppIcon.of(switch (objectType) {
            case DbCopyObjectTypeEnum.VIEW -> AppIconEnum.VIEW;
            case DbCopyObjectTypeEnum.PROCEDURE -> AppIconEnum.PROCEDURE;
            case DbCopyObjectTypeEnum.FUNCTION -> AppIconEnum.FUNCTION;
            case DbCopyObjectTypeEnum.TRIGGER -> AppIconEnum.TRIGGER;
            case DbCopyObjectTypeEnum.EVENT -> AppIconEnum.HISTORY;
            default -> AppIconEnum.TABLE;
        });
    }
}
