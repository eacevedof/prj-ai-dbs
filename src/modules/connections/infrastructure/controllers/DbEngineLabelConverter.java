package modules.connections.infrastructure.controllers;

import java.util.Map;

import javafx.util.StringConverter;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;

/**
 * El motor en el desplegable del dialogo de conexion (ConnectionDialogController): se ve su nombre ("PostgreSQL") y se
 * guarda su clave ("pgsql").
 */
final class DbEngineLabelConverter extends StringConverter<String> {

    @Override
    public String toString(String dbEngine) {
        return dbEngine == null ? "" : __(DbEngineEnum.LABELS.getOrDefault(dbEngine, dbEngine));
    }

    @Override
    public String fromString(String label) {
        return DbEngineEnum.LABELS.entrySet().stream()
            .filter(entry -> __(entry.getValue()).equals(label))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElse(label);
    }
}
