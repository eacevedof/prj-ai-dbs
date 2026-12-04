package modules.aichat.infrastructure.repositories;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.aichat.domain.enums.AiSessionModeEnum;

/**
 * El modo de la sesion del chat con IA en el propio servidor. Por defecto, solo lectura: asi una sentencia que el
 * ReadOnlySqlGuard tome por lectura y no lo sea tampoco puede escribir. Solo una escritura permitida (check "Escritura
 * IA" o el permiso del usuario) la pasa a lectura y escritura, y en cuanto acaba vuelve a solo lectura. Se pone antes de
 * cada herramienta SQL, porque es barato y sobrevive a una reconexion de la sesion.
 * <p>
 * Por motor: MySQL y PostgreSQL por sesion (con autocommit, Connection.setReadOnly no basta en pgjdbc), SQLite con
 * PRAGMA query_only. SQL Server no tiene equivalente por sesion: ahi solo queda el guard.
 */
public final class AiSessionWriterJdbcRepository {

    private final TargetSessionFactory targetSessionFactory;

    private AiSessionWriterJdbcRepository() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static AiSessionWriterJdbcRepository getInstance() {
        return new AiSessionWriterJdbcRepository();
    }

    /**
     * Un fallo del servidor al poner el modo sube como SQLException hasta el controller (un repositorio no captura): sin
     * poder fijar el solo lectura no se ejecuta la herramienta.
     * @throws SQLException si la sesion no acepta la sentencia
     */
    public void setSessionReadOnly(String connectionUuid, String sessionKey) throws SQLException {
        setSessionMode(AiSessionModeEnum.READ_ONLY_STATEMENT_BY_ENGINE, connectionUuid, sessionKey);
    }

    /**
     * @throws SQLException si la sesion no acepta la sentencia: entonces no se lanza la escritura
     */
    public void setSessionReadWrite(String connectionUuid, String sessionKey) throws SQLException {
        setSessionMode(AiSessionModeEnum.READ_WRITE_STATEMENT_BY_ENGINE, connectionUuid, sessionKey);
    }

    private void setSessionMode(Map<String, String> statementByEngine, String connectionUuid, String sessionKey) throws SQLException {
        String modeStatement = statementByEngine.get(targetSessionFactory.getDbEngine(connectionUuid));
        if (modeStatement == null) return;

        Connection connection = targetSessionFactory.getSession(connectionUuid, sessionKey);
        try (Statement statement = connection.createStatement()) {
            statement.execute(modeStatement);
        }
    }
}
