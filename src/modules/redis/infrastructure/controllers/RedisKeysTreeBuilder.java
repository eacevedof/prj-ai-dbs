package modules.redis.infrastructure.controllers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.scene.control.TreeItem;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.redis.domain.enums.RedisKeyEnum;

/**
 * Las claves leidas por SCAN como arbol de RedisTabController: "user:1:name" queda en user › 1 › name; las carpetas
 * cuentan sus claves.
 */
final class RedisKeysTreeBuilder {

    private static final String KEY_SEPARATOR = ":";

    TreeItem<RedisKeyNode> getRoot(List<Map<String, Object>> loadedKeys) {
        TreeItem<RedisKeyNode> root = new TreeItem<>();
        Map<String, TreeItem<RedisKeyNode>> foldersByPath = new LinkedHashMap<>();
        List<Map<String, Object>> sortedKeys = new ArrayList<>(loadedKeys);
        sortedKeys.sort((left, right) -> String.valueOf(left.get(RedisKeyEnum.KEY)).compareTo(String.valueOf(right.get(RedisKeyEnum.KEY))));
        for (Map<String, Object> key : sortedKeys) {
            String fullKey = String.valueOf(key.get(RedisKeyEnum.KEY));
            String[] parts = fullKey.split(KEY_SEPARATOR, -1);
            TreeItem<RedisKeyNode> parent = root;
            StringBuilder path = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                path.append(parts[i]).append(KEY_SEPARATOR);
                TreeItem<RedisKeyNode> currentParent = parent;
                parent = foldersByPath.computeIfAbsent(path.toString(), folderPath -> {
                    TreeItem<RedisKeyNode> folder = new TreeItem<>();
                    currentParent.getChildren().add(folder);
                    return folder;
                });
                parent.setValue(new RedisKeyNode(parts[i], null, "", 0, parent.getValue() == null ? 1 : parent.getValue().count() + 1));
            }
            long ttlMs = key.get(RedisKeyEnum.TTL_MS) instanceof Number number ? number.longValue() : -1;
            parent.getChildren().add(new TreeItem<>(new RedisKeyNode(parts[parts.length - 1], fullKey, getTrimmedString(key.get(RedisKeyEnum.TYPE)), ttlMs, 0)));
        }
        return root;
    }
}
