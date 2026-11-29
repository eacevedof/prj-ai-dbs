package modules.connections.infrastructure.components;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Como se abre una conexion JDBC contra una BD destino (MySQL/MariaDB, PostgreSQL, SQL Server o un fichero SQLite): la
 * URL y las propiedades de cada driver. Lo usan la prueba de conexion y las sesiones de trabajo (arbol de objetos y
 * editor). No conoce las conexiones guardadas: recibe un JdbcTarget (lo monta ConnectionAdapterFactory, que es quien
 * decide si es un servidor, un SQLite o la BD de trabajo de "Ficheros").
 */
public final class TargetJdbcComponent {

    public static final String DRIVER_MYSQL = "mysql";
    public static final String DRIVER_PGSQL = "pgsql";
    public static final String DRIVER_MSSQL = "mssql";

    private static final int CONNECT_TIMEOUT_MS = 8000;
    // el driver de PostgreSQL necesita una BD: sin ella, la de mantenimiento
    private static final String PGSQL_DEFAULT_DATABASE = "postgres";

    /**
     * Un servidor: driver (DRIVER_*), host y puerto (los de la conexion o los del tunel SSH), credenciales, la BD inicial
     * ("" = ninguna) y el nombre con el que la app se presenta al servidor.
     */
    public record JdbcTarget(
        String driver,
        String host,
        int port,
        String userName,
        String userPassword,
        String databaseName,
        String applicationName
    ) {
    }

    private TargetJdbcComponent() {
    }

    public static TargetJdbcComponent getInstance() {
        return new TargetJdbcComponent();
    }

    /**
     * socketTimeoutMs = 0 en las sesiones de trabajo: una query larga no debe cortarse sola (para eso esta Cancelar).
     * @throws SQLException
     */
    public Connection openServerConnection(JdbcTarget jdbcTarget, int socketTimeoutMs) throws SQLException {
        return DriverManager.getConnection(getJdbcUrl(jdbcTarget), getProperties(jdbcTarget, socketTimeoutMs));
    }

    /**
     * Un fichero SQLite (ruta absoluta). Si no existe, el driver lo crea vacio: quien llama decide antes si eso vale.
     * @throws SQLException
     */
    public Connection openSqliteConnection(String sqlitePath) throws SQLException {
        Properties sqliteProperties = new Properties();
        // espera a que otro proceso suelte el bloqueo en vez de fallar al momento
        sqliteProperties.setProperty("busy_timeout", String.valueOf(CONNECT_TIMEOUT_MS));
        return DriverManager.getConnection("jdbc:sqlite:" + sqlitePath, sqliteProperties);
    }

    /**
     * Con tunel SSH (feature 12) se entra por 127.0.0.1 y el puerto local del tunel. En PostgreSQL la BD es obligatoria
     * (sin ella, "postgres").
     */
    private String getJdbcUrl(JdbcTarget jdbcTarget) {
        String host = jdbcTarget.host();
        int port = jdbcTarget.port();
        if (DRIVER_PGSQL.equals(jdbcTarget.driver())) {
            String databaseName = jdbcTarget.databaseName().isEmpty() ? PGSQL_DEFAULT_DATABASE : jdbcTarget.databaseName();
            return "jdbc:postgresql://%s:%d/%s".formatted(host, port, databaseName);
        }
        // SQL Server: la BD inicial va en las propiedades (databaseName), no en la URL
        if (DRIVER_MSSQL.equals(jdbcTarget.driver())) return "jdbc:sqlserver://%s:%d".formatted(host, port);
        return "jdbc:mysql://%s:%d/%s".formatted(host, port, jdbcTarget.databaseName());
    }

    private Properties getProperties(JdbcTarget jdbcTarget, int socketTimeoutMs) {
        Properties properties = new Properties();
        properties.setProperty("user", jdbcTarget.userName());
        properties.setProperty("password", jdbcTarget.userPassword());
        if (DRIVER_PGSQL.equals(jdbcTarget.driver())) {
            // el driver de pg cuenta en segundos
            properties.setProperty("connectTimeout", String.valueOf(CONNECT_TIMEOUT_MS / 1000));
            properties.setProperty("socketTimeout", String.valueOf(socketTimeoutMs / 1000));
            properties.setProperty("sslmode", "prefer");
            properties.setProperty("ApplicationName", jdbcTarget.applicationName());
            // la rejilla manda los valores como texto: que el servidor los convierta al tipo de la columna
            properties.setProperty("stringtype", "unspecified");
            return properties;
        }
        if (DRIVER_MSSQL.equals(jdbcTarget.driver())) {
            if (!jdbcTarget.databaseName().isEmpty()) properties.setProperty("databaseName", jdbcTarget.databaseName());
            // loginTimeout en segundos, socketTimeout en ms
            properties.setProperty("loginTimeout", String.valueOf(CONNECT_TIMEOUT_MS / 1000));
            properties.setProperty("socketTimeout", String.valueOf(socketTimeoutMs));
            // cifrado sin validar el certificado: los SQL Server locales y de docker traen uno autofirmado (como el
            // sslMode PREFERRED de MySQL)
            properties.setProperty("encrypt", "true");
            properties.setProperty("trustServerCertificate", "true");
            properties.setProperty("applicationName", jdbcTarget.applicationName());
            return properties;
        }
        properties.setProperty("connectTimeout", String.valueOf(CONNECT_TIMEOUT_MS));
        properties.setProperty("socketTimeout", String.valueOf(socketTimeoutMs));
        // servidores sin TLS (local, docker) y MySQL 8 con caching_sha2_password sin TLS
        properties.setProperty("sslMode", "PREFERRED");
        properties.setProperty("allowPublicKeyRetrieval", "true");
        return properties;
    }
}
