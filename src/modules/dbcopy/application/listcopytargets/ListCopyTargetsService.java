package modules.dbcopy.application.listcopytargets;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

/**
 * Las conexiones destino del dialogo de copiar BD: cualquier motor SQL (Ficheros no: sus tablas nuevas no tendrian
 * fichero), solo las abiertas en la ventana y la de origen. Por defecto, otra conexion del mismo motor (lo normal es
 * copiar entre servidores); si no hay, otra cualquiera; al duplicar (preferida = la de origen), la misma.
 */
public final class ListCopyTargetsService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;

    private ListCopyTargetsDto listCopyTargetsDto;

    private ListCopyTargetsService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
    }

    public static ListCopyTargetsService getInstance() {
        return new ListCopyTargetsService();
    }

    public ListCopyTargetsResultDto invoke(ListCopyTargetsDto listCopyTargetsDto) {
        this.listCopyTargetsDto = listCopyTargetsDto;
        String sourceConnectionUuid = listCopyTargetsDto.getSourceConnectionUuid();
        ConnectionEntity sourceConnection = null;
        String sourceConnectionName = "";
        ConnectionEntity firstOtherSameEngine = null;
        ConnectionEntity firstOtherConnection = null;
        List<Map<String, Object>> targetConnections = new ArrayList<>();
        List<ConnectionEntity> allConnections = connectionsReaderSqliteRepository.getAllConnections();
        String sourceEngine = allConnections.stream()
            .filter(connectionEntity -> connectionEntity.getConnectionUuid().equals(sourceConnectionUuid))
            // Ficheros copia como SQLite: su "mismo motor" es SQLite
            .map(connectionEntity -> DbEngineEnum.FILES.equals(connectionEntity.getDbEngine()) ? DbEngineEnum.SQLITE : connectionEntity.getDbEngine())
            .findFirst()
            .orElse("");
        for (ConnectionEntity connectionEntity : allConnections) {
            boolean isSource = connectionEntity.getConnectionUuid().equals(sourceConnectionUuid);
            if (isSource) sourceConnectionName = connectionEntity.getConnectionName();
            if (!isTarget(connectionEntity, isSource)) continue;
            targetConnections.add(connectionEntity.toPrimitives());
            if (isSource) {
                sourceConnection = connectionEntity;
                continue;
            }
            if (firstOtherConnection == null) firstOtherConnection = connectionEntity;
            if (firstOtherSameEngine == null && connectionEntity.getDbEngine().equals(sourceEngine)) firstOtherSameEngine = connectionEntity;
        }
        ConnectionEntity otherConnection = firstOtherSameEngine != null ? firstOtherSameEngine : firstOtherConnection;
        boolean isSameConnectionPreferred = sourceConnectionUuid.equals(listCopyTargetsDto.getPreferredTargetConnectionUuid());
        ConnectionEntity defaultTarget = otherConnection != null && !isSameConnectionPreferred ? otherConnection : sourceConnection;
        return ListCopyTargetsResultDto.fromPrimitives(Primitives.of(
            "sourceConnectionName", sourceConnectionName,
            "targetConnections", targetConnections,
            "defaultTargetConnectionUuid", defaultTarget == null ? "" : defaultTarget.getConnectionUuid()
        ));
    }

    /**
     * Un motor SQL y, si se filtra por abiertas, abierta (la de origen lo esta siempre).
     */
    private boolean isTarget(ConnectionEntity connectionEntity, boolean isSource) {
        if (!DbEngineEnum.isSql(connectionEntity.getDbEngine())) return false;
        if (isSource || !listCopyTargetsDto.isOpenConnectionsOnly()) return true;
        return listCopyTargetsDto.getOpenConnectionUuids().contains(connectionEntity.getConnectionUuid());
    }
}
