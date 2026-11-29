package modules.connections.domain.services;

import modules.connections.domain.enums.DbEngineEnum;

/**
 * Los valores por defecto que comparten alta, edicion y prueba de una conexion: el motor y el puerto que se toman si
 * el formulario los deja vacios.
 */
public final class ConnectionDefaultsResolver {

    private ConnectionDefaultsResolver() {
    }

    public static ConnectionDefaultsResolver getInstance() {
        return new ConnectionDefaultsResolver();
    }

    /**
     * db_engine vacio = mysql.
     */
    public String getDbEngine(String dbEngine) {
        return dbEngine.isEmpty() ? DbEngineEnum.DEFAULT : dbEngine;
    }

    /**
     * Puerto 0 (vacio) = el del motor.
     */
    public int getPort(String dbEngine, int port) {
        return port == 0 ? DbEngineEnum.getDefaultPort(getDbEngine(dbEngine)) : port;
    }
}
