package modules.connections.infrastructure.factories;

import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.AbstractTargetDbReaderRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderDiskRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderHttpTunnelRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderJdbcRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderMongoRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderRedisRepository;
import modules.connections.infrastructure.repositories.TargetDbReaderSqliteSshRepository;

/**
 * El repositorio de la BD destino de una conexion segun por donde se llega a ella: el tunel HTTP (cualquier motor),
 * Redis, MongoDB, el disco (Ficheros) o JDBC (el resto de motores SQL).
 */
public final class TargetDbReaderRepositoryFactory {

    private TargetDbReaderRepositoryFactory() {
    }

    public static TargetDbReaderRepositoryFactory getInstance() {
        return new TargetDbReaderRepositoryFactory();
    }

    public AbstractTargetDbReaderRepository getRepository(ConnectionEntity connectionEntity) {
        if (connectionEntity.isHttpEnabled()) return TargetDbReaderHttpTunnelRepository.getInstance();
        if (connectionEntity.isSqliteOverSsh()) return TargetDbReaderSqliteSshRepository.getInstance();
        return switch (connectionEntity.getDbEngine()) {
            case DbEngineEnum.REDIS -> TargetDbReaderRedisRepository.getInstance();
            case DbEngineEnum.MONGODB -> TargetDbReaderMongoRepository.getInstance();
            case DbEngineEnum.FILES -> TargetDbReaderDiskRepository.getInstance();
            default -> TargetDbReaderJdbcRepository.getInstance();
        };
    }
}
