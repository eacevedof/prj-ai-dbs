package modules.connections.infrastructure.components;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;

/**
 * El tunel SSH de una conexion (feature 12): abre la sesion SSH y reenvia un puerto local libre (127.0.0.1:N) al host y
 * puerto de la BD vistos desde el servidor SSH. JDBC se conecta luego a 127.0.0.1:N.
 * Claves de host: la primera vez se aceptan y se guardan en <AIDBS_HOME>/known_hosts; si luego cambian, la conexion
 * falla (posible suplantacion), como hace ssh con StrictHostKeyChecking=accept-new.
 * No conoce las conexiones guardadas: recibe un SshTarget con lo que necesita (lo monta ConnectionAdapterFactory).
 */
public final class SshTunnelComponent {

    public static final String LOCAL_HOST = "127.0.0.1";
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int SERVER_ALIVE_INTERVAL_MS = 30000;

    /**
     * Un tunel abierto: la sesion SSH (para cerrarla) y el puerto local por el que entra JDBC.
     */
    public record OpenTunnel(Session session, int localPort) {
    }

    /**
     * A donde se abre: el servidor SSH con sus credenciales (password, clave privada y passphrase: vacios = sin ellos),
     * el host y puerto de la BD vistos desde el y el fichero known_hosts (se crea vacio si no existe).
     */
    public record SshTarget(
        String sshHost,
        int sshPort,
        String sshUser,
        String sshPassword,
        String sshPrivateKeyPath,
        String sshPassphrase,
        String targetHost,
        int targetPort,
        String knownHostsPath
    ) {
    }

    private SshTunnelComponent() {
    }

    public static SshTunnelComponent getInstance() {
        return new SshTunnelComponent();
    }

    /**
     * @throws JSchException host inalcanzable, credenciales, clave de host cambiada o reenvio rechazado
     */
    public OpenTunnel open(SshTarget sshTarget) throws JSchException {
        Session session = openSession(sshTarget);
        try {
            int localPort = session.setPortForwardingL(LOCAL_HOST, 0, sshTarget.targetHost(), sshTarget.targetPort());
            return new OpenTunnel(session, localPort);
        }
        catch (JSchException e) {
            session.disconnect();
            throw e;
        }
    }

    /**
     * La sesion SSH conectada, sin reenvio de puerto (misma known_hosts y credenciales que open). Quien la pide la cierra.
     * @throws JSchException host inalcanzable, credenciales o clave de host cambiada
     */
    public Session openSession(SshTarget sshTarget) throws JSchException {
        JSch jsch = new JSch();
        jsch.setKnownHosts(getKnownHostsPath(sshTarget.knownHostsPath()));
        if (!sshTarget.sshPrivateKeyPath().isEmpty()) {
            String passphrase = sshTarget.sshPassphrase();
            jsch.addIdentity(sshTarget.sshPrivateKeyPath(), passphrase.isEmpty() ? null : passphrase);
        }

        Session session = jsch.getSession(sshTarget.sshUser(), sshTarget.sshHost(), sshTarget.sshPort());
        if (!sshTarget.sshPassword().isEmpty()) {
            session.setPassword(sshTarget.sshPassword());
        }
        session.setConfig("StrictHostKeyChecking", "accept-new");
        session.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password");
        session.setServerAliveInterval(SERVER_ALIVE_INTERVAL_MS);
        session.connect(CONNECT_TIMEOUT_MS);
        return session;
    }

    public void close(OpenTunnel openTunnel) {
        if (openTunnel != null && openTunnel.session().isConnected()) {
            openTunnel.session().disconnect();
        }
    }

    /**
     * El fichero se crea vacio si no existe: JSch lo necesita para poder apuntar las claves nuevas.
     */
    private String getKnownHostsPath(String knownHostsFile) {
        Path knownHostsPath = Path.of(knownHostsFile);
        try {
            Files.createDirectories(knownHostsPath.getParent());
            if (Files.notExists(knownHostsPath)) {
                Files.createFile(knownHostsPath);
            }
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return knownHostsPath.toString();
    }
}
