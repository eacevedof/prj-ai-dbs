package modules.connections.infrastructure.components.sqlitessh;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.services.SqliteSshCommandBuilder;
import modules.connections.domain.services.SqliteSshErrorMapper;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;

/**
 * Lanza sqlite3 en el servidor por un canal exec de una sesion SSH ya abierta (sin reenvio de puerto), uno por sentencia.
 * Ningun metodo publico recibe una linea de comandos: la unica que llega a setCommand sale de SqliteSshCommandBuilder
 * y el SQL va por la entrada estandar, tras su guard. Ni password ni passphrase pasan por aqui: solo se usa la sesion.
 */
public final class SqliteSshClientComponent {

    private static final int CHANNEL_CONNECT_TIMEOUT_MS = 10000;
    private static final int CLOSE_WAIT_TIMEOUT_MS = 10000;
    private static final int CLOSE_POLL_MS = 20;

    private final Session session;
    private final String remotePath;
    private final SqliteSshCommandBuilder commandBuilder = SqliteSshCommandBuilder.getInstance();
    private final SqliteSshErrorMapper errorMapper = SqliteSshErrorMapper.getInstance();
    private final SqliteSshOutputParser outputParser = SqliteSshOutputParser.getInstance();
    private volatile ChannelExec currentChannel;
    private volatile boolean cancelled;
    private volatile InputStream currentStdout;

    private SqliteSshClientComponent(Session session, String remotePath) {
        this.session = session;
        this.remotePath = remotePath;
    }

    public static SqliteSshClientComponent getInstance(Session session, String remotePath) {
        return new SqliteSshClientComponent(session, remotePath);
    }

    /**
     * @return la version de sqlite3 del servidor, ya comprobada como soportada
     * @throws SQLException sqlite3 no existe, falla o es demasiado vieja
     */
    public String getSupportedVersion() throws SQLException {
        ChannelExec channel = null;
        ByteArrayOutputStream errorBuffer = new ByteArrayOutputStream();
        try {
            channel = openChannel(commandBuilder.getVersionCommand(), new byte[0], errorBuffer);
            ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
            try (InputStream ignored = currentStdout) {
                currentStdout.transferTo(outputBuffer);
            }
            throwIfFailed(channel, errorBuffer);
            String version = commandBuilder.getVersion(outputBuffer.toString(StandardCharsets.UTF_8));
            if (!commandBuilder.isSupportedVersion(version)) {
                throw new SQLException(errorMapper.getOldVersionMessage(version));
            }
            return version;
        }
        catch (JSchException | IOException | IllegalArgumentException e) {
            throw new SQLException(e.getMessage(), e);
        }
        finally {
            closeChannel(channel);
        }
    }

    /**
     * @param maxRows 0 = sin tope
     * @throws SQLException sentencia no segura (sin abrir canal), error de sqlite3, canal cancelado o salida rota
     */
    public HttpTunnelResult execute(String statement, int maxRows) throws SQLException {
        if (!commandBuilder.isSafeStatement(statement)) {
            throw new SQLException(__(ConnectionsMessageEnum.SQLITE_SSH_NO_DOT_LINES));
        }

        cancelled = false;
        ChannelExec channel = null;
        ByteArrayOutputStream errorBuffer = new ByteArrayOutputStream();
        try {
            channel = openChannel(
                commandBuilder.getRemoteCommand(remotePath),
                commandBuilder.getStdin(statement).getBytes(StandardCharsets.UTF_8),
                errorBuffer
            );
            HttpTunnelResult result;
            try (InputStream ignored = currentStdout) {
                result = outputParser.getResult(currentStdout, maxRows);
            }
            boolean cutByMaxRows = maxRows > 0 && result.getRows().size() >= maxRows;
            if (!cutByMaxRows || cancelled) {
                throwIfFailed(channel, errorBuffer);
            }
            return result;
        }
        catch (JSchException | IOException | IllegalArgumentException e) {
            throw new SQLException(getSessionFailureMessage(channel, errorBuffer, e), e);
        }
        finally {
            closeChannel(channel);
        }
    }

    public boolean isConnected() {
        return session.isConnected();
    }

    /**
     * Desconecta el canal en curso (si lo hay); la lectura que lo espera acaba con SQLException.
     */
    public void cancel() {
        cancelled = true;
        ChannelExec channel = currentChannel;
        if (channel != null) {
            channel.disconnect();
        }
    }

    public void close() {
        ChannelExec channel = currentChannel;
        if (channel != null) {
            channel.disconnect();
        }
        if (session.isConnected()) {
            session.disconnect();
        }
    }

    /**
     * El unico sitio con openChannel y setCommand; command sale siempre de SqliteSshCommandBuilder.
     */
    private ChannelExec openChannel(String command, byte[] stdin, ByteArrayOutputStream errorBuffer) throws JSchException, IOException {
        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        currentChannel = channel;
        channel.setCommand(command);
        channel.setInputStream(new ByteArrayInputStream(stdin));
        channel.setErrStream(errorBuffer);
        currentStdout = channel.getInputStream();
        if (currentStdout == null) {
            throw new IOException("ssh channel without output");
        }
        channel.connect(CHANNEL_CONNECT_TIMEOUT_MS);
        return channel;
    }

    private void closeChannel(ChannelExec channel) {
        if (channel != null) {
            channel.disconnect();
        }
        currentChannel = null;
    }

    private void throwIfFailed(ChannelExec channel, ByteArrayOutputStream errorBuffer) throws SQLException {
        long deadline = System.currentTimeMillis() + CLOSE_WAIT_TIMEOUT_MS;
        while (!channel.isClosed() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(CLOSE_POLL_MS);
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int exitStatus = channel.getExitStatus();
        String error = errorBuffer.toString(StandardCharsets.UTF_8);
        if (exitStatus != 0 || !error.isEmpty()) {
            throw new SQLException(errorMapper.getMessage(exitStatus, error, remotePath));
        }
    }

    private String getSessionFailureMessage(ChannelExec channel, ByteArrayOutputStream errorBuffer, Exception cause) {
        String error = errorBuffer.toString(StandardCharsets.UTF_8);
        if (cancelled || (channel != null && !error.isEmpty())) {
            return errorMapper.getMessage(channel == null ? -1 : channel.getExitStatus(), error, remotePath);
        }
        return cause.getMessage();
    }
}
