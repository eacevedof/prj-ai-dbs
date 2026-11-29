package modules.workspace.infrastructure.repositories;

import java.util.List;
import java.util.Map;

import modules.shared.infrastructure.repositories.AbstractSqliteRepository;

/**
 * app_workspace_state: una fila por dato del espacio de trabajo (lectura).
 */
public final class WorkspaceStateReaderSqliteRepository extends AbstractSqliteRepository {

    private WorkspaceStateReaderSqliteRepository() {
    }

    public static WorkspaceStateReaderSqliteRepository getInstance() {
        return new WorkspaceStateReaderSqliteRepository();
    }

    /**
     * null si no se ha guardado nunca. El valor tal cual (sin recortar: un filtro puede llevar espacios).
     */
    public String getStateValue(String stateKey) {
        String sql = """
            -- getStateValue
            SELECT state_value
            FROM `app_workspace_state`
            WHERE 1=1
            AND state_key = ?
            """;
        List<Map<String, Object>> rows = query(sql, stateKey);
        if (rows.isEmpty() || rows.getFirst().get("state_value") == null) return null;
        return String.valueOf(rows.getFirst().get("state_value"));
    }
}
