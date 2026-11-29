package modules.workspace.infrastructure.repositories;

import modules.shared.infrastructure.repositories.AbstractSqliteRepository;

/**
 * app_workspace_state: una fila por dato del espacio de trabajo (escritura).
 */
public final class WorkspaceStateWriterSqliteRepository extends AbstractSqliteRepository {

    private WorkspaceStateWriterSqliteRepository() {
    }

    public static WorkspaceStateWriterSqliteRepository getInstance() {
        return new WorkspaceStateWriterSqliteRepository();
    }

    public void upsertState(String stateKey, String stateValue, String updatedAt) {
        String sql = """
            -- upsertState
            INSERT INTO `app_workspace_state` (state_key, state_value, updated_at)
            VALUES (?, ?, ?)
            ON CONFLICT(state_key) DO UPDATE SET state_value = excluded.state_value, updated_at = excluded.updated_at
            """;
        execute(sql, stateKey, stateValue, updatedAt);
    }

    /**
     * Restablecer espacio de trabajo: fuera todo lo guardado. Devuelve cuantas filas se borraron.
     */
    public int deleteAllStates() {
        String sql = """
            -- deleteAllStates
            DELETE FROM `app_workspace_state`
            """;
        return execute(sql);
    }
}
