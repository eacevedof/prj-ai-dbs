package modules.mongo.application.renamedatabase;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mongodb.MongoException;
import com.mongodb.MongoSocketException;
import com.mongodb.MongoTimeoutException;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.mongo.domain.enums.MongoConfigEnum;
import modules.mongo.domain.enums.MongoKeyEnum;
import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.services.MongoDatabaseNameValidator;
import modules.mongo.infrastructure.factories.MongoRepositoryFactory;
import modules.mongo.infrastructure.repositories.AbstractDocumentsReaderRepository;
import modules.mongo.infrastructure.repositories.AbstractDocumentsWriterRepository;
import modules.mongo.domain.exceptions.MongoModuleException;

/**
 * "Renombrar BD" en MongoDB, que no tiene renameDatabase: cada coleccion pasa a la BD nueva con renameCollection
 * (datos e indices; entre BDs el servidor copia y borra), y la vieja desaparece sola al quedarse sin colecciones. La
 * BD nueva no debe existir. Si una coleccion falla (una vista, un cluster con sharding), se para y se dice cuantas se
 * movieron: las demas siguen en la original. En una conexion de produccion pide confirmacion (428).
 */
public final class RenameMongoDatabaseService {

    private final MongoDatabaseNameValidator mongoDatabaseNameValidator;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final MongoRepositoryFactory mongoRepositoryFactory;
    private RenameMongoDatabaseDto renameMongoDatabaseDto;

    private RenameMongoDatabaseService() {
        this.mongoDatabaseNameValidator = MongoDatabaseNameValidator.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.mongoRepositoryFactory = MongoRepositoryFactory.getInstance();
    }

    public static RenameMongoDatabaseService getInstance() {
        return new RenameMongoDatabaseService();
    }

    /**
     * @throws MongoModuleException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public RenameMongoDatabaseResultDto invoke(RenameMongoDatabaseDto renameMongoDatabaseDto) {
        this.renameMongoDatabaseDto = renameMongoDatabaseDto;
        failIfWrongInput();
        failIfProductionNotConfirmed();

        String databaseName = renameMongoDatabaseDto.getDatabaseName();
        String newDatabaseName = renameMongoDatabaseDto.getNewDatabaseName();
        int movedCollections = 0;
        try {
            AbstractDocumentsReaderRepository documentsReaderRepository = mongoRepositoryFactory.getReaderRepository(
                renameMongoDatabaseDto.getConnectionUuid(), renameMongoDatabaseDto.getSessionKey()
            );
            if (documentsReaderRepository.getDatabaseNames("").contains(newDatabaseName)) {
                throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.DATABASE_X_ALREADY_EXISTS, newDatabaseName));
            }
            List<String> collectionNames = getCollectionNames(documentsReaderRepository.getCollections(databaseName));
            if (collectionNames.isEmpty()) {
                throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.DATABASE_X_HAS_NO_COLLECTIONS, databaseName));
            }
            AbstractDocumentsWriterRepository documentsWriterRepository = mongoRepositoryFactory.getWriterRepository(
                renameMongoDatabaseDto.getConnectionUuid(), renameMongoDatabaseDto.getSessionKey()
            );
            for (String collectionName : collectionNames) {
                documentsWriterRepository.moveCollection(databaseName, collectionName, newDatabaseName);
                movedCollections++;
            }
        }
        // red o tiempo agotado: el servidor no esta (503); un error del servidor es de la peticion (400). Con lo que ya
        // se movio, para que se sepa donde esta cada coleccion
        catch (MongoSocketException | MongoTimeoutException e) {
            throw MongoModuleException.serviceUnavailableCustom(__(
                MongoMessageEnum.RENAME_X_TO_X_STOPPED_AFTER_X_X, databaseName, newDatabaseName, movedCollections, e.getMessage()
            ));
        }
        catch (MongoException e) {
            throw MongoModuleException.badRequestCustom(__(
                MongoMessageEnum.RENAME_X_TO_X_STOPPED_AFTER_X_X, databaseName, newDatabaseName, movedCollections, e.getMessage()
            ));
        }
        return RenameMongoDatabaseResultDto.fromPrimitives(Primitives.of(
            "newDatabaseName", newDatabaseName,
            "movedCollections", movedCollections
        ));
    }

    /**
     * Las colecciones (y vistas) de la BD, sin las internas (system.*), que el servidor rehace solo.
     */
    private List<String> getCollectionNames(List<Map<String, Object>> collections) {
        List<String> collectionNames = new ArrayList<>();
        for (Map<String, Object> collection : collections) {
            String collectionName = getTrimmedString(collection.get(MongoKeyEnum.NAME));
            if (!collectionName.startsWith(MongoConfigEnum.SYSTEM_COLLECTION_PREFIX)) collectionNames.add(collectionName);
        }
        return collectionNames;
    }

    /**
     * @throws MongoModuleException
     */
    private void failIfProductionNotConfirmed() {
        if (renameMongoDatabaseDto.isConfirmed()) return;
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(renameMongoDatabaseDto.getConnectionUuid());
        if (connectionEntity == null || !connectionEntity.isProduction()) return;
        throw MongoModuleException.preconditionRequiredCustom(__(
            MongoMessageEnum.PRODUCTION_X_CONFIRM_X, connectionEntity.getConnectionName(),
            "rename " + renameMongoDatabaseDto.getDatabaseName() + " to " + renameMongoDatabaseDto.getNewDatabaseName()
        ));
    }

    /**
     * @throws MongoModuleException
     */
    private void failIfWrongInput() {
        if (renameMongoDatabaseDto.getConnectionUuid().isEmpty() || renameMongoDatabaseDto.getSessionKey().isEmpty()
            || renameMongoDatabaseDto.getDatabaseName().isEmpty()) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid, sessionKey, databaseName"));
        }
        String databaseName = renameMongoDatabaseDto.getDatabaseName();
        String newDatabaseName = renameMongoDatabaseDto.getNewDatabaseName();
        if (!mongoDatabaseNameValidator.isValid(newDatabaseName)) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.INVALID_DATABASE_NAME_X, newDatabaseName));
        }
        if (mongoDatabaseNameValidator.isSystemDatabase(databaseName)) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.SYSTEM_DATABASE_X_NOT_RENAMABLE, databaseName));
        }
        if (newDatabaseName.equals(databaseName)) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.SAME_DATABASE_NAME_X, newDatabaseName));
        }
    }
}
