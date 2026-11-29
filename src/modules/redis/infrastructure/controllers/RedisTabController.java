package modules.redis.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.HBox;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.components.uuid.UuidGenerator;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.infrastructure.controllers.ConnectionViewController;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.factories.RedisSessionFactory;

import modules.redis.domain.enums.RedisConfigEnum;
import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.application.changekey.ChangeKeyDto;
import modules.redis.application.createkey.CreateKeyDto;
import modules.redis.application.getkeyvalue.GetKeyValueDto;
import modules.redis.application.getkeyvalue.GetKeyValueResultDto;
import modules.redis.application.scankeys.ScanKeysDto;
import modules.redis.application.changekey.ChangeKeyService;
import modules.redis.application.createkey.CreateKeyService;
import modules.redis.application.getkeyvalue.GetKeyValueService;
import modules.redis.application.scankeys.ScanKeysService;

/**
 * La pestaña de una conexion Redis: a la izquierda las claves (SCAN por patron, por tandas, agrupadas por los ":" de
 * su nombre); a la derecha el valor de la elegida, editable segun su tipo, y una consola como redis-cli
 * (RedisConsoleController, incluida). El navegador y la consola llevan cada uno su sesion y su cola (RedisSessionWorker:
 * Jedis no es seguro entre hilos). Todo lo que hace red va en segundo plano.
 */
public final class RedisTabController extends AbstractFxController implements ConnectionViewController {

    private static final String TAB_PREFIX = "ctab-";
    private static final int KEYS_PER_LOAD = 500;

    @FXML
    private RedisConsoleController consoleController;
    @FXML
    private TextField patternField;
    @FXML
    private Button moreButton;
    @FXML
    private TreeView<RedisKeyNode> keysTreeView;
    @FXML
    private Label keysStatusLabel;
    @FXML
    private TabPane redisTabPane;
    @FXML
    private Label keyNameLabel;
    @FXML
    private Label keyTypeLabel;
    @FXML
    private Label keyInfoLabel;
    @FXML
    private Button ttlButton;
    @FXML
    private Button renameButton;
    @FXML
    private Button deleteKeyButton;
    @FXML
    private Button reloadValueButton;
    @FXML
    private TextArea stringValueArea;
    @FXML
    private TableView<List<String>> valueTableView;
    @FXML
    private HBox editBar;
    @FXML
    private TextField itemFieldField;
    @FXML
    private TextField itemValueField;
    @FXML
    private TextField itemScoreField;
    @FXML
    private Button saveItemButton;
    @FXML
    private Button removeItemButton;
    @FXML
    private Label valueStatusLabel;
    private String connectionUuid = "";
    private String tabUuid = "";
    private String browserSessionKey = "";
    private final RedisSessionWorker browserWorker = new RedisSessionWorker("redis-browser");
    private final RedisSessionWorker consoleWorker = new RedisSessionWorker("redis-console");
    private final List<Map<String, Object>> loadedKeys = new ArrayList<>();
    private String nextCursor = RedisConfigEnum.SCAN_FIRST_CURSOR;
    private GetKeyValueResultDto currentValue;
    private final RedisTtlFormatter redisTtlFormatter = new RedisTtlFormatter();
    private final RedisNewKeyDialog redisNewKeyDialog = new RedisNewKeyDialog();
    private final RedisKeysTreeBuilder redisKeysTreeBuilder = new RedisKeysTreeBuilder();
    private RedisValueEditor valueEditor;

    @FXML
    private void initialize() {
        valueEditor = new RedisValueEditor(
            valueTableView, stringValueArea, editBar, List.of(itemFieldField, itemValueField, itemScoreField), saveItemButton, removeItemButton
        );
        keysTreeView.setRoot(new TreeItem<>());
        keysTreeView.setCellFactory(treeView -> new RedisKeyTreeCell());
        keysTreeView.getSelectionModel().selectedItemProperty().addListener((observable, oldItem, newItem) -> {
            if (newItem != null && newItem.getValue() != null && newItem.getValue().fullKey() != null) loadValue(newItem.getValue().fullKey());
        });
        valueTableView.getSelectionModel().selectedItemProperty().addListener((observable, oldRow, newRow) -> {
            if (currentValue != null) valueEditor.fillEditFields(currentValue.getType(), newRow);
        });
    }

    @Override
    public void setup(Map<String, Object> connection) {
        connectionUuid = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        tabUuid = UuidGenerator.getInstance().getUniqueIdWithPrefix(TAB_PREFIX);
        browserSessionKey = tabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.REDIS_BROWSER;
        String consoleSessionKey = tabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.REDIS_CONSOLE;
        consoleController.setup(connectionUuid, consoleSessionKey, consoleWorker, getTrimmedString(connection.get(ConnectionsKeyEnum.DATABASE_NAME)));
        onScan();
    }

    @Override
    public void close() {
        browserWorker.shutdownNow();
        consoleWorker.shutdownNow();
        // shutdownNow descarta lo encolado, pero la tarea en curso sigue usando su Jedis (la E/S del socket no atiende la
        // interrupcion): se espera a que acabe antes de cerrar la sesion; si se cuelga, se cierra igual al cabo del tope
        startDaemon(() -> {
            browserWorker.awaitTermination();
            consoleWorker.awaitTermination();
            RedisSessionFactory.getInstance().closeSessions(tabUuid);
        }, "close-redis-sessions");
    }

    /**
     * Empieza el SCAN de nuevo con el patron.
     */
    @FXML
    private void onScan() {
        loadedKeys.clear();
        nextCursor = RedisConfigEnum.SCAN_FIRST_CURSOR;
        keysTreeView.getRoot().getChildren().clear();
        loadKeys();
    }

    @FXML
    private void onMore() {
        loadKeys();
    }

    /**
     * "Nueva clave": nombre, tipo y su primer elemento (un hash necesita campo; un zset, score) y caducidad opcional.
     * Al crearla se vuelve a buscar y se abre su valor.
     */
    @FXML
    private void onNewKey() {
        Map<String, Object> newKeyForm = redisNewKeyDialog.askNewKey(getNewKeyPrefix(), keysTreeView.getScene() == null ? null : keysTreeView.getScene().getWindow());
        if (newKeyForm == null) return;
        Map<String, Object> newKey = Primitives.merge(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", browserSessionKey
        ), newKeyForm);
        keysStatusLabel.setText(__("Creando..."));
        browserWorker.run(
            () -> CreateKeyService.getInstance().invoke(CreateKeyDto.fromPrimitives(newKey)).getKey(),
            createdKey -> {
                onScan();
                loadValue(createdKey);
            },
            throwable -> {
                keysStatusLabel.setText(getErrorMessage(throwable));
                showError(throwable);
            }
        );
    }

    /**
     * El patron de busqueda sin el comodin final ("user:*" -> "user:"): la clave nueva suele ir en esa carpeta.
     */
    private String getNewKeyPrefix() {
        String pattern = patternField.getText().trim();
        return pattern.endsWith("*") && !pattern.substring(0, pattern.length() - 1).contains("*")
            ? pattern.substring(0, pattern.length() - 1)
            : "";
    }

    /**
     * Una pagina de KEYS_PER_LOAD claves desde el cursor (las vueltas de SCAN las da ScanKeysService).
     */
    private void loadKeys() {
        String pattern = patternField.getText().trim();
        String startCursor = nextCursor;
        moreButton.setDisable(true);
        keysStatusLabel.setText(__("Buscando..."));
        browserWorker.run(() -> ScanKeysService.getInstance().invoke(ScanKeysDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "pattern", pattern, "cursor", startCursor, "count", KEYS_PER_LOAD
        ))), scanKeysResultDto -> {
            loadedKeys.addAll(scanKeysResultDto.getKeys());
            nextCursor = scanKeysResultDto.getNextCursor();
            boolean isComplete = scanKeysResultDto.isComplete();
            moreButton.setDisable(isComplete);
            rebuildTree();
            keysStatusLabel.setText(isComplete ? __("{0} clave(s)", loadedKeys.size()) : __("{0} clave(s) · hay más (Más)", loadedKeys.size()));
        }, throwable -> keysStatusLabel.setText(getErrorMessage(throwable)));
    }

    private void rebuildTree() {
        keysTreeView.setRoot(redisKeysTreeBuilder.getRoot(loadedKeys));
    }

    @FXML
    private void onReloadValue() {
        if (currentValue != null) loadValue(currentValue.getKey());
    }

    private void loadValue(String key) {
        valueStatusLabel.setText(__("Leyendo..."));
        browserWorker.run(
            () -> GetKeyValueService.getInstance().invoke(GetKeyValueDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "key", key
            ))),
            this::showValue,
            throwable -> {
                currentValue = null;
                showValueControls(false);
                keyNameLabel.setText(key);
                valueStatusLabel.setText(getErrorMessage(throwable));
            }
        );
    }

    private void showValue(GetKeyValueResultDto keyValue) {
        currentValue = keyValue;
        redisTabPane.getSelectionModel().selectFirst();
        keyNameLabel.setText(keyValue.getKey());
        keyTypeLabel.setText(keyValue.getType().toUpperCase(java.util.Locale.ROOT));
        keyTypeLabel.setVisible(true);
        keyInfoLabel.setText(redisTtlFormatter.getTtlText(keyValue.getTtlMs()) + " · " + (RedisKeyEnum.TYPE_STRING.equals(keyValue.getType())
            ? __("{0} bytes", keyValue.getSize()) : __("{0} elemento(s)", keyValue.getSize())));
        showValueControls(true);

        boolean isString = RedisKeyEnum.TYPE_STRING.equals(keyValue.getType());
        stringValueArea.setVisible(isString);
        valueTableView.setVisible(!isString);
        if (isString) {
            stringValueArea.setText(keyValue.getStringValue());
            stringValueArea.setEditable(!keyValue.isBinary());
        }
        else {
            valueEditor.fillTable(keyValue);
        }
        valueEditor.configureEditBar(keyValue);
        int shownRows = keyValue.getRows().size();
        valueStatusLabel.setText(keyValue.isBinary() ? __("Valor binario: se ve en hexadecimal y no se edita aquí (usa la consola).")
            : !isString && shownRows < keyValue.getSize() ? __("Se ven los primeros {0} de {1}.", shownRows, keyValue.getSize()) : "");
    }

    @FXML
    private void onSaveItem() {
        if (currentValue == null) return;
        String key = currentValue.getKey();
        Map<String, Object> change = valueEditor.getSaveChange(currentValue.getType());
        if (change != null) applyChange(key, change, () -> loadValue(key));
    }

    @FXML
    private void onRemoveItem() {
        if (currentValue == null) return;
        String key = currentValue.getKey();
        Map<String, Object> change = valueEditor.getRemoveChange(currentValue.getType());
        if (change != null) applyChange(key, change, () -> loadValue(key));
    }

    @FXML
    private void onSetTtl() {
        if (currentValue == null) return;
        String key = currentValue.getKey();
        TextInputDialog ttlInputDialog = new TextInputDialog(currentValue.getTtlMs() > 0 ? String.valueOf(TimeUnit.MILLISECONDS.toSeconds(currentValue.getTtlMs())) : "");
        ThemeComponent.getInstance().applyTo(ttlInputDialog);
        ttlInputDialog.setTitle(__("Caducidad"));
        ttlInputDialog.setHeaderText(__("Segundos hasta que {0} caduque (vacío = no caduca nunca)", key));
        Optional<String> seconds = ttlInputDialog.showAndWait();
        if (seconds.isEmpty()) return;
        String ttlSeconds = seconds.get().trim();
        applyChange(key, ttlSeconds.isEmpty()
            ? Primitives.of("operation", RedisKeyEnum.OP_PERSIST)
            : Primitives.of("operation", RedisKeyEnum.OP_EXPIRE, "ttlSeconds", ttlSeconds), () -> loadValue(key));
    }

    @FXML
    private void onRenameKey() {
        if (currentValue == null) return;
        String key = currentValue.getKey();
        TextInputDialog newKeyInputDialog = new TextInputDialog(key);
        ThemeComponent.getInstance().applyTo(newKeyInputDialog);
        newKeyInputDialog.setTitle(__("Renombrar clave"));
        newKeyInputDialog.setHeaderText(__("Nuevo nombre para {0} (si ya existe, se sobrescribe)", key));
        Optional<String> newKey = newKeyInputDialog.showAndWait();
        if (newKey.isEmpty() || newKey.get().isEmpty() || newKey.get().equals(key)) return;
        applyChange(key, Primitives.of("operation", RedisKeyEnum.OP_RENAME, "newKey", newKey.get()), () -> {
            onScan();
            loadValue(newKey.get());
        });
    }

    @FXML
    private void onDeleteKey() {
        if (currentValue == null) return;
        String key = currentValue.getKey();
        if (!isDeleteConfirmed(__("¿Borrar la clave {0}?", key))) return;
        applyChange(key, Primitives.of("operation", RedisKeyEnum.OP_DELETE), () -> {
            currentValue = null;
            showValueControls(false);
            keyNameLabel.setText(__("(borrada) {0}", key));
            stringValueArea.setVisible(false);
            valueTableView.setVisible(false);
            loadedKeys.removeIf(loadedKey -> key.equals(loadedKey.get(RedisKeyEnum.KEY)));
            rebuildTree();
        });
    }

    /**
     * Un cambio del navegador; en produccion, borrar y renombrar preguntan antes (428) y se repite confirmado.
     */
    private void applyChange(String key, Map<String, Object> change, Runnable onDone) {
        applyChange(key, change, onDone, false);
    }

    private void applyChange(String key, Map<String, Object> change, Runnable onDone, boolean isConfirmed) {
        valueStatusLabel.setText(__("Guardando..."));
        browserWorker.run(
            () -> ChangeKeyService.getInstance().invoke(ChangeKeyDto.fromPrimitives(Primitives.merge(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", browserSessionKey, "key", key, "isConfirmed", isConfirmed
            ), change))),
            changeKeyResultDto -> {
                valueStatusLabel.setText(__("Hecho ({0})", changeKeyResultDto.getAffected()));
                onDone.run();
            },
            throwable -> {
                if (isPreconditionRequired(throwable) && isProductionConfirmed(__("Operación destructiva en PRODUCCIÓN"), throwable.getMessage())) {
                    applyChange(key, change, onDone, true);
                    return;
                }
                valueStatusLabel.setText(getErrorMessage(throwable));
            }
        );
    }

    private void showValueControls(boolean isVisible) {
        keyTypeLabel.setVisible(isVisible);
        if (!isVisible) keyInfoLabel.setText("");
        for (Button button : List.of(ttlButton, renameButton, deleteKeyButton, reloadValueButton)) button.setDisable(!isVisible);
        if (!isVisible) {
            editBar.setVisible(false);
            editBar.setManaged(false);
        }
    }

}
