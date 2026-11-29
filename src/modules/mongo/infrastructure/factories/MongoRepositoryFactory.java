package modules.mongo.infrastructure.factories;

import java.util.ArrayList;
import java.util.List;

import modules.connections.infrastructure.components.httptunnel.HttpTunnelCellDecoder;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelClientComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;
import modules.connections.infrastructure.factories.MongoSessionFactory;

import modules.mongo.infrastructure.components.MongoHttpTunnelComponent;
import modules.mongo.infrastructure.repositories.AbstractDocumentsReaderRepository;
import modules.mongo.infrastructure.repositories.AbstractDocumentsWriterRepository;
import modules.mongo.infrastructure.repositories.AbstractMongoShellRepository;
import modules.mongo.infrastructure.repositories.DocumentsReaderHttpTunnelRepository;
import modules.mongo.infrastructure.repositories.DocumentsReaderMongoRepository;
import modules.mongo.infrastructure.repositories.DocumentsWriterHttpTunnelRepository;
import modules.mongo.infrastructure.repositories.DocumentsWriterMongoRepository;
import modules.mongo.infrastructure.repositories.MongoShellHttpTunnelRepository;
import modules.mongo.infrastructure.repositories.MongoShellRepository;

/**
 * Los repositorios de MongoDB de una conexion, sobre la sesion de esa clave: por el driver (directo o SSH) o, si la
 * conexion va por el tunel HTTP, por el tunel. Los servicios piden aqui y no saben por donde va.
 */
public final class MongoRepositoryFactory {

    private MongoRepositoryFactory() {
    }

    public static MongoRepositoryFactory getInstance() {
        return new MongoRepositoryFactory();
    }

    /**
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AbstractDocumentsReaderRepository getReaderRepository(String connectionUuid, String sessionKey) {
        MongoSessionFactory mongoSessionFactory = MongoSessionFactory.getInstance();
        if (mongoSessionFactory.isHttpTunnel(connectionUuid)) {
            return DocumentsReaderHttpTunnelRepository.getInstance(getTunnelComponent(mongoSessionFactory.getTunnelClient(connectionUuid, sessionKey)));
        }
        return DocumentsReaderMongoRepository.getInstance(mongoSessionFactory.getSession(connectionUuid, sessionKey));
    }

    /**
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AbstractDocumentsWriterRepository getWriterRepository(String connectionUuid, String sessionKey) {
        MongoSessionFactory mongoSessionFactory = MongoSessionFactory.getInstance();
        if (mongoSessionFactory.isHttpTunnel(connectionUuid)) {
            return DocumentsWriterHttpTunnelRepository.getInstance(getTunnelComponent(mongoSessionFactory.getTunnelClient(connectionUuid, sessionKey)));
        }
        return DocumentsWriterMongoRepository.getInstance(mongoSessionFactory.getSession(connectionUuid, sessionKey));
    }

    /**
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AbstractMongoShellRepository getShellRepository(String connectionUuid, String sessionKey) {
        MongoSessionFactory mongoSessionFactory = MongoSessionFactory.getInstance();
        if (mongoSessionFactory.isHttpTunnel(connectionUuid)) {
            return MongoShellHttpTunnelRepository.getInstance(getTunnelComponent(mongoSessionFactory.getTunnelClient(connectionUuid, sessionKey)));
        }
        return MongoShellRepository.getInstance(mongoSessionFactory.getSession(connectionUuid, sessionKey));
    }

    /**
     * El canal del tunel HTTP para MongoHttpTunnelComponent, que no conoce el cliente: cada resultado como el texto de
     * la primera columna de sus filas.
     */
    private MongoHttpTunnelComponent getTunnelComponent(HttpTunnelClientComponent httpTunnelClientComponent) {
        HttpTunnelCellDecoder httpTunnelCellDecoder = HttpTunnelCellDecoder.getInstance();
        return MongoHttpTunnelComponent.getInstance((query, databaseName, isBatch) -> {
            List<List<String>> results = new ArrayList<>();
            for (HttpTunnelResult result : httpTunnelClientComponent.execute(query, databaseName, isBatch)) {
                List<String> rowTexts = new ArrayList<>();
                for (List<byte[]> row : result.getRows()) rowTexts.add(row.isEmpty() ? null : httpTunnelCellDecoder.getText(row.getFirst()));
                results.add(rowTexts);
            }
            return results;
        });
    }
}
