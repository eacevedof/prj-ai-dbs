package modules.aichat.domain.services;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import modules.shared.domain.Primitives;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;

/**
 * Si una conexion es local para el chat con IA: en las locales el check "Escritura IA" sale marcado (la IA escribe sin
 * preguntar). Local = SQLite o Ficheros en este equipo, o un servidor en 127.x o localhost. Con tunel SSH o HTTP nunca:
 * ahi 127.0.0.1 es el servidor remoto, no este equipo.
 */
public final class AiLocalConnectionDetector {

    // una IPv4 127.x.x.x completa: "127.evil.com" es un nombre remoto
    private static final Pattern LOOPBACK_PATTERN = Pattern.compile("127(\\.\\d{1,3}){3}");
    private static final String LOCALHOST = "localhost";

    private AiLocalConnectionDetector() {
    }

    public static AiLocalConnectionDetector getInstance() {
        return new AiLocalConnectionDetector();
    }

    /**
     * @param connection las claves de {@link ConnectionsKeyEnum} (GetConnectionService)
     * @param dbEngine   el motor real de la conexion (TargetSessionFactory.getDbEngine)
     */
    public boolean isLocal(Map<String, Object> connection, String dbEngine) {
        if (Primitives.getBool(connection.get(ConnectionsKeyEnum.SSH_ENABLED))) return false;
        if (Primitives.getBool(connection.get(ConnectionsKeyEnum.HTTP_ENABLED))) return false;
        if (DbEngineEnum.SQLITE.equals(dbEngine) || DbEngineEnum.FILES.equals(dbEngine)) return true;

        String host = Primitives.getTrimmedString(connection.get(ConnectionsKeyEnum.HOST)).toLowerCase(Locale.ROOT);
        return LOOPBACK_PATTERN.matcher(host).matches() || LOCALHOST.equals(host);
    }
}
