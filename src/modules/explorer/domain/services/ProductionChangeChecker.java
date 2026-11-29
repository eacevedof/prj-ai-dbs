package modules.explorer.domain.services;

import java.util.ArrayList;
import java.util.List;

import static core.config.Global.__;

import modules.connections.domain.entities.ConnectionEntity;

import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Lo que comparten los servicios del arbol que cambian la BD destino (crear, alterar, renombrar, eliminar): en una
 * conexion de produccion no se toca nada sin confirmar (428). El servicio lee la conexion y se la pasa.
 */
public final class ProductionChangeChecker {

    private ProductionChangeChecker() {
    }

    public static ProductionChangeChecker getInstance() {
        return new ProductionChangeChecker();
    }

    /**
     * productionMessage: el texto del aviso, con el nombre de la conexion como {0} y despues messageArguments.
     * connectionEntity null (la conexion no existe) no se para aqui.
     * @throws ExplorerException 428 si la conexion es de produccion y no viene confirmado
     */
    public void failIfProductionNotConfirmed(
        boolean isConfirmed, ConnectionEntity connectionEntity, String productionMessage, Object... messageArguments
    ) {
        if (isConfirmed) return;
        if (connectionEntity == null || !connectionEntity.isProduction()) return;
        List<Object> arguments = new ArrayList<>();
        arguments.add(connectionEntity.getConnectionName());
        arguments.addAll(List.of(messageArguments));
        throw ExplorerException.preconditionRequiredCustom(__(productionMessage, arguments.toArray()));
    }
}
