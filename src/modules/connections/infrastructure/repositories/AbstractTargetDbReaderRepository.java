package modules.connections.infrastructure.repositories;

import java.sql.SQLException;

import com.jcraft.jsch.JSchException;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * La BD destino de una conexion guardada (no la BD local de la app), una fuente por repositorio: JDBC, Redis, MongoDB,
 * el tunel HTTP o el disco (Ficheros). Lo elige TargetDbReaderRepositoryFactory segun la conexion.
 */
public abstract class AbstractTargetDbReaderRepository {

    /**
     * Abre y cierra una conexion (y su tunel SSH si lo lleva) y devuelve la version del servidor. Lo que falle (host,
     * credenciales, red, tunel) sube como SQLException para que el servicio lo trate igual en todos los motores.
     */
    public abstract String getServerVersion(ConnectionEntity connectionEntity) throws SQLException;

    /**
     * El fallo del tunel sube como SQLException con su propio mensaje: asi se distingue de un fallo de la BD.
     */
    protected SshTunnelComponent.OpenTunnel openTunnel(ConnectionEntity connectionEntity) throws SQLException {
        try {
            return SshTunnelComponent.getInstance().open(ConnectionAdapterFactory.getInstance().getSshTarget(connectionEntity));
        }
        catch (JSchException e) {
            throw new SQLException(__(ConnectionsMessageEnum.SSH_TUNNEL_FAILED_X, e.getMessage()), e);
        }
    }
}
