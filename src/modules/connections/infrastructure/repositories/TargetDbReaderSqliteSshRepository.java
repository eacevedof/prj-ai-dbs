package modules.connections.infrastructure.repositories;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import com.jcraft.jsch.JSchException;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * Un SQLite del servidor SSH leido con sqlite3 por un canal exec (sin JDBC ni reenvio de puerto).
 */
public final class TargetDbReaderSqliteSshRepository extends AbstractTargetDbReaderRepository {

    private static final String PROBE_FILE_SQL = "SELECT count(*) FROM sqlite_master";
    private static final String VERSION_SQL = "SELECT sqlite_version()";

    private TargetDbReaderSqliteSshRepository() {
    }

    public static TargetDbReaderSqliteSshRepository getInstance() {
        return new TargetDbReaderSqliteSshRepository();
    }

    /**
     * Ademas de la version de sqlite3 lanza una consulta al fichero: sin ella una ruta que no existe no fallaria.
     */
    @Override
    public String getServerVersion(ConnectionEntity connectionEntity) throws SQLException {
        try (Connection connection = openConnection(connectionEntity);
             Statement statement = connection.createStatement()) {
            statement.executeQuery(PROBE_FILE_SQL).close();
            try (ResultSet resultSet = statement.executeQuery(VERSION_SQL)) {
                return resultSet.next() ? resultSet.getString(1) : "";
            }
        }
    }

    private Connection openConnection(ConnectionEntity connectionEntity) throws SQLException {
        try {
            return ConnectionAdapterFactory.getInstance().getSqliteSshConnection(connectionEntity);
        }
        catch (JSchException e) {
            throw new SQLException(__(ConnectionsMessageEnum.SSH_TUNNEL_FAILED_X, e.getMessage()), e);
        }
    }
}
