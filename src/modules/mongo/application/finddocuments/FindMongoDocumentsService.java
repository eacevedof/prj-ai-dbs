package modules.mongo.application.finddocuments;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.mongodb.MongoException;
import com.mongodb.MongoExecutionTimeoutException;
import com.mongodb.MongoSocketException;
import com.mongodb.MongoTimeoutException;

import org.bson.Document;
import org.bson.json.JsonParseException;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.mongo.domain.enums.MongoKeyEnum;
import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.services.MongoDocumentFormatter;
import modules.mongo.infrastructure.factories.MongoRepositoryFactory;
import modules.mongo.infrastructure.repositories.AbstractDocumentsReaderRepository;
import modules.mongo.domain.exceptions.MongoModuleException;

/**
 * Una pagina de documentos de una coleccion para el navegador: filtro y orden en JSON (como en mongosh), salto y
 * limite. Devuelve la tabla (un campo por columna) y cada documento en JSON, y cuantos cumplen el filtro. Hace red.
 */
public final class FindMongoDocumentsService {

    private final MongoDocumentFormatter mongoDocumentFormatter;
    private final MongoRepositoryFactory mongoRepositoryFactory;
    private FindMongoDocumentsDto findMongoDocumentsDto;

    private FindMongoDocumentsService() {
        this.mongoDocumentFormatter = MongoDocumentFormatter.getInstance();
        this.mongoRepositoryFactory = MongoRepositoryFactory.getInstance();
    }

    public static FindMongoDocumentsService getInstance() {
        return new FindMongoDocumentsService();
    }

    /**
     * @throws MongoModuleException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public FindMongoDocumentsResultDto invoke(FindMongoDocumentsDto findMongoDocumentsDto) {
        this.findMongoDocumentsDto = findMongoDocumentsDto;
        failIfWrongInput();
        Document filter = getParsed(findMongoDocumentsDto.getFilterJson(), "filter");
        Document sort = getParsed(findMongoDocumentsDto.getSortJson(), "sort");
        String databaseName = findMongoDocumentsDto.getDatabaseName();
        String collectionName = findMongoDocumentsDto.getCollectionName();
        try {
            AbstractDocumentsReaderRepository documentsReaderRepository = mongoRepositoryFactory.getReaderRepository(
                findMongoDocumentsDto.getConnectionUuid(), findMongoDocumentsDto.getSessionKey()
            );
            long startNanos = System.nanoTime();
            List<Document> documents = documentsReaderRepository.findDocuments(
                databaseName, collectionName, filter, sort, findMongoDocumentsDto.getSkip(), findMongoDocumentsDto.getLimit()
            );
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            long totalCount;
            try {
                totalCount = documentsReaderRepository.countDocuments(databaseName, collectionName, filter);
            }
            catch (MongoExecutionTimeoutException e) {
                totalCount = -1;
            }
            Map<String, Object> documentsTable = mongoDocumentFormatter.getTable(documents);
            return FindMongoDocumentsResultDto.fromPrimitives(Primitives.of(
                MongoKeyEnum.COLUMNS, documentsTable.get(MongoKeyEnum.COLUMNS),
                MongoKeyEnum.ROWS, documentsTable.get(MongoKeyEnum.ROWS),
                "documentsJson", documents.stream().map(mongoDocumentFormatter::getPrettyJson).toList(),
                "totalCount", totalCount,
                "elapsedMs", elapsedMs
            ));
        }
        // red o tiempo agotado: el servidor no esta (503), no es un fallo de la peticion (400)
        catch (MongoSocketException | MongoTimeoutException e) {
            throw MongoModuleException.serviceUnavailableCustom(__(MongoMessageEnum.COULD_NOT_READ_X_X, databaseName + "." + collectionName, e.getMessage()));
        }
        catch (MongoException e) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.COULD_NOT_READ_X_X, databaseName + "." + collectionName, e.getMessage()));
        }
    }

    /**
     * @throws MongoModuleException
     */
    private Document getParsed(String json, String fieldName) {
        try {
            return mongoDocumentFormatter.getParsedDocument(json);
        }
        catch (JsonParseException e) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.INVALID_JSON_X_X, fieldName, e.getMessage()));
        }
    }

    /**
     * @throws MongoModuleException
     */
    private void failIfWrongInput() {
        if (findMongoDocumentsDto.getConnectionUuid().isEmpty() || findMongoDocumentsDto.getSessionKey().isEmpty()) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid, sessionKey"));
        }
        if (findMongoDocumentsDto.getDatabaseName().isEmpty() || findMongoDocumentsDto.getCollectionName().isEmpty()) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.FIELD_IS_REQUIRED_X, "databaseName, collectionName"));
        }
    }
}
