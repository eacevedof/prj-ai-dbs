package modules.aichat.domain.services;

import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;

/**
 * Si el servidor puede mantener la sesion del chat en solo lectura (AiSessionWriterJdbcRepository): MySQL, PostgreSQL y
 * SQLite por sesion. SQL Server no tiene equivalente, y por un tunel HTTP cada peticion es una conexion nueva, asi que
 * ahi el unico freno a una escritura es el ReadOnlySqlGuard. Dominio puro: no toca la BD.
 */
public final class AiSessionReadOnlyDetector {

    private static final List<String> ENGINES_WITH_SESSION_READ_ONLY = List.of(DbEngineEnum.MYSQL, DbEngineEnum.PGSQL, DbEngineEnum.SQLITE);

    private AiSessionReadOnlyDetector() {
    }

    public static AiSessionReadOnlyDetector getInstance() {
        return new AiSessionReadOnlyDetector();
    }

    /**
     * @param connection las claves de {@link ConnectionsKeyEnum} (GetConnectionService)
     * @param dbEngine   el motor real de la conexion (TargetSessionFactory.getDbEngine)
     */
    public boolean isEnforced(Map<String, Object> connection, String dbEngine) {
        if (Primitives.getBool(connection.get(ConnectionsKeyEnum.HTTP_ENABLED))) return false;
        return ENGINES_WITH_SESSION_READ_ONLY.contains(dbEngine);
    }
}
