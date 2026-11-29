package modules.redis.infrastructure.controllers;

import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;

import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;

import static core.config.Global.__;

import modules.redis.domain.enums.RedisKeyEnum;

/**
 * Una fila del arbol de claves de RedisTabController: la carpeta con su numero de claves o la clave con el icono de su
 * tipo, y en el tooltip su nombre entero, tipo y caducidad.
 */
final class RedisKeyTreeCell extends TreeCell<RedisKeyNode> {

    private final RedisTtlFormatter redisTtlFormatter = new RedisTtlFormatter();

    @Override
    protected void updateItem(RedisKeyNode keyNode, boolean isEmpty) {
        super.updateItem(keyNode, isEmpty);
        if (isEmpty || keyNode == null) {
            setText(null);
            setGraphic(null);
            setTooltip(null);
            return;
        }
        setMnemonicParsing(false);
        if (keyNode.fullKey() == null) {
            setText(keyNode.label() + " (" + keyNode.count() + ")");
            setGraphic(AppIcon.of(AppIconEnum.FOLDER));
            setTooltip(null);
            return;
        }
        setText(keyNode.label().isEmpty() ? __("(vacío)") : keyNode.label());
        setGraphic(AppIcon.of(getTypeIcon(keyNode.type())));
        setTooltip(new Tooltip(keyNode.fullKey() + "\n" + keyNode.type() + " · " + redisTtlFormatter.getTtlText(keyNode.ttlMs())));
    }

    private String getTypeIcon(String type) {
        return switch (type) {
            case RedisKeyEnum.TYPE_STRING -> AppIconEnum.TEXT;
            case RedisKeyEnum.TYPE_HASH -> AppIconEnum.TABLE;
            case RedisKeyEnum.TYPE_LIST -> AppIconEnum.QUERY;
            case RedisKeyEnum.TYPE_SET, RedisKeyEnum.TYPE_ZSET -> AppIconEnum.COLUMN;
            default -> AppIconEnum.MESSAGES;
        };
    }
}
