package modules.connections.infrastructure.factories;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;

import modules.shared.domain.enums.SharedConfigEnum;
import modules.shared.domain.services.SqlLiteralQuoter;
import static modules.shared.domain.Primitives.getInt;

import core.boot.BootPathsEnum;
import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.MongoClientComponent;
import modules.connections.infrastructure.components.RedisClientComponent;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.components.TargetJdbcComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelClientComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelSessionComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelUrlBuilder;
import modules.connections.infrastructure.components.httptunnel.RedisHttpTunnelSessionComponent;
import modules.connections.infrastructure.components.sqlitessh.SqliteSshClientComponent;
import modules.connections.infrastructure.components.sqlitessh.SqliteSshSessionComponent;
import modules.connections.domain.exceptions.SqliteFileNotFoundException;

/**
 * El puente entre una conexion guardada (ConnectionEntity) y los componentes que hablan con la BD destino (JDBC, SSH,
 * MongoDB, Redis, tunel HTTP), que no conocen las conexiones: aqui se monta lo que cada uno necesita (su record de
 * destino) y se elige como se abre (servidor, fichero SQLite o la BD de trabajo de "Ficheros"). Lo usan las factorias
 * de sesiones y los repositorios de la prueba de conexion.
 */
public final class ConnectionAdapterFactory {

    private static final String KNOWN_HOSTS_FILE = "known_hosts";

    private ConnectionAdapterFactory() {
    }

    public static ConnectionAdapterFactory getInstance() {
        return new ConnectionAdapterFactory();
    }

    /**
     * El tunel SSH (feature 12) hacia el host y puerto de la BD vistos desde el servidor SSH.
     */
    public SshTunnelComponent.SshTarget getSshTarget(ConnectionEntity connectionEntity) {
        return new SshTunnelComponent.SshTarget(
            connectionEntity.getSshHost(),
            connectionEntity.getSshPort(),
            connectionEntity.getSshUser(),
            connectionEntity.getSshPassword(),
            connectionEntity.getSshPrivateKeyPath(),
            connectionEntity.getSshPassphrase(),
            connectionEntity.getHost(),
            connectionEntity.getPort(),
            Path.of(BootPathsEnum.getPathAppHome(), KNOWN_HOSTS_FILE).toString()
        );
    }

    /**
     * La conexion JDBC (host y puerto: los de la conexion o los del tunel SSH). "Ficheros" abre su SQLite de trabajo (se
     * crea vacio la primera vez; los ficheros de la carpeta se cargan en el al abrir la conexion). Un SQLite cuyo
     * fichero no existe falla en vez de crearlo vacio, que es lo que haria el driver (puede ser una ruta mal escrita):
     * la UI pregunta antes de crearlo (SqliteFileNotFoundException lleva la ruta).
     * @throws SqliteFileNotFoundException si el fichero de un SQLite local no existe
     * @throws SQLException
     */
    public Connection getJdbcConnection(ConnectionEntity connectionEntity, String host, int port, int socketTimeoutMs) throws SQLException {
        TargetJdbcComponent targetJdbcComponent = TargetJdbcComponent.getInstance();
        String dbEngine = connectionEntity.getDbEngine();
        if (DbEngineEnum.FILES.equals(dbEngine)) {
            return targetJdbcComponent.openSqliteConnection(getFilesWorkingDbPath(connectionEntity));
        }
        if (DbEngineEnum.SQLITE.equals(dbEngine)) {
            Path sqliteFile = Path.of(connectionEntity.getDatabaseName());
            String sqlitePath = sqliteFile.toAbsolutePath().toString();
            if (!Files.isRegularFile(sqliteFile)) {
                // con el nombre delante, como cualquier otra conexion que falla al abrirse
                String message = __(
                    ConnectionsMessageEnum.CONNECTION_X_FAILED_X, connectionEntity.getConnectionName(), __(ConnectionsMessageEnum.SQLITE_FILE_X_NOT_FOUND, sqlitePath)
                );
                throw SqliteFileNotFoundException.notFoundCustom(message, sqlitePath);
            }
            return targetJdbcComponent.openSqliteConnection(sqlitePath);
        }
        return targetJdbcComponent.openServerConnection(new TargetJdbcComponent.JdbcTarget(
            getJdbcDriver(dbEngine),
            host,
            port,
            connectionEntity.getUserName(),
            connectionEntity.getUserPassword(),
            connectionEntity.getDatabaseName(),
            SharedConfigEnum.APP_NAME
        ), socketTimeoutMs);
    }

    /**
     * host y port: los de la conexion (o una cadena mongodb://) o los del tunel SSH.
     */
    public MongoClientComponent.MongoTarget getMongoTarget(ConnectionEntity connectionEntity, String host, int port) {
        return new MongoClientComponent.MongoTarget(
            host, port, connectionEntity.getUserName(), connectionEntity.getUserPassword(), SharedConfigEnum.APP_NAME
        );
    }

    /**
     * host y port: los de la conexion o los del tunel SSH. El indice de BD es la "Base de datos" de la conexion (0 si va
     * vacia).
     */
    public RedisClientComponent.RedisTarget getRedisTarget(ConnectionEntity connectionEntity, String host, int port) {
        return new RedisClientComponent.RedisTarget(
            host, port, connectionEntity.getUserName(), connectionEntity.getUserPassword(), getInt(connectionEntity.getDatabaseName()), SharedConfigEnum.APP_NAME
        );
    }

    /**
     * Feature 13: el cliente del tunel HTTP de la conexion, con el segmento de URL de su motor.
     */
    public HttpTunnelClientComponent getHttpTunnelClient(ConnectionEntity connectionEntity) {
        return HttpTunnelClientComponent.getInstance(new HttpTunnelClientComponent.HttpTunnelTarget(
            connectionEntity.getHttpUrl(),
            getTunnelEngine(connectionEntity.getDbEngine()),
            connectionEntity.getHttpTimeoutS(),
            connectionEntity.getHost(),
            connectionEntity.getPort(),
            connectionEntity.getUserName(),
            connectionEntity.getUserPassword(),
            SharedConfigEnum.APP_NAME
        ));
    }

    /**
     * Una sesion SQL por el tunel HTTP como java.sql.Connection. MySQL y SQL Server recuerdan la BD activa; PostgreSQL
     * sin BD va a "postgres", como por JDBC. Los ? se cambian por literales con las comillas del motor.
     */
    public Connection getHttpTunnelConnection(ConnectionEntity connectionEntity) {
        String dbEngine = connectionEntity.getDbEngine();
        boolean isPgsql = DbEngineEnum.PGSQL.equals(dbEngine);
        String databaseName = connectionEntity.getDatabaseName();
        String initialDatabase = databaseName.isEmpty() && isPgsql ? DbEngineEnum.PGSQL_DEFAULT_DATABASE : databaseName;
        boolean isDatabaseRemembered = !isPgsql && !DbEngineEnum.SQLITE.equals(dbEngine);
        SqlLiteralQuoter sqlLiteralQuoter = SqlLiteralQuoter.getInstance(dbEngine);
        return HttpTunnelSessionComponent.getInstance(
            getHttpTunnelClient(connectionEntity), isDatabaseRemembered, initialDatabase, sqlLiteralQuoter::getInlined
        ).getConnection();
    }

    /**
     * task-005: un SQLite del servidor SSH como java.sql.Connection de solo lectura (sqlite3 por un canal exec, sin
     * reenvio de puerto). Si sqlite3 no existe o es demasiado viejo, la sesion SSH se cierra y el error sube.
     * @throws JSchException host inalcanzable, credenciales o clave de host cambiada
     * @throws SQLException sqlite3 ausente, antiguo o roto
     */
    public Connection getSqliteSshConnection(ConnectionEntity connectionEntity) throws JSchException, SQLException {
        Session session = SshTunnelComponent.getInstance().openSession(getSshTarget(connectionEntity));
        SqliteSshClientComponent sqliteSshClientComponent = SqliteSshClientComponent.getInstance(session, connectionEntity.getDatabaseName());
        try {
            sqliteSshClientComponent.getSupportedVersion();
        }
        catch (SQLException | RuntimeException e) {
            sqliteSshClientComponent.close();
            throw e;
        }
        return SqliteSshSessionComponent.getInstance(sqliteSshClientComponent).getConnection();
    }

    /**
     * Redis por el tunel HTTP, con el indice de BD de la conexion.
     */
    public RedisHttpTunnelSessionComponent getRedisHttpTunnelSession(ConnectionEntity connectionEntity) {
        return RedisHttpTunnelSessionComponent.getInstance(getHttpTunnelClient(connectionEntity), connectionEntity.getDatabaseName());
    }

    /**
     * @throws SQLException si no se puede crear la carpeta
     */
    private String getFilesWorkingDbPath(ConnectionEntity connectionEntity) throws SQLException {
        Path workingDbFile = Path.of(BootPathsEnum.getPathFilesWorkingDb(connectionEntity.getConnectionUuid())).toAbsolutePath();
        try {
            Files.createDirectories(workingDbFile.getParent());
        }
        catch (IOException e) {
            throw new SQLException(e.getMessage(), e);
        }
        return workingDbFile.toString();
    }

    private String getJdbcDriver(String dbEngine) {
        return switch (dbEngine) {
            case DbEngineEnum.PGSQL -> TargetJdbcComponent.DRIVER_PGSQL;
            case DbEngineEnum.MSSQL -> TargetJdbcComponent.DRIVER_MSSQL;
            default -> TargetJdbcComponent.DRIVER_MYSQL;
        };
    }

    private String getTunnelEngine(String dbEngine) {
        return switch (dbEngine) {
            case DbEngineEnum.PGSQL -> HttpTunnelUrlBuilder.ENGINE_PGSQL;
            case DbEngineEnum.SQLITE -> HttpTunnelUrlBuilder.ENGINE_SQLITE;
            case DbEngineEnum.MSSQL -> HttpTunnelUrlBuilder.ENGINE_MSSQL;
            case DbEngineEnum.REDIS -> HttpTunnelUrlBuilder.ENGINE_REDIS;
            case DbEngineEnum.MONGODB -> HttpTunnelUrlBuilder.ENGINE_MONGODB;
            default -> HttpTunnelUrlBuilder.ENGINE_MYSQL;
        };
    }
}
