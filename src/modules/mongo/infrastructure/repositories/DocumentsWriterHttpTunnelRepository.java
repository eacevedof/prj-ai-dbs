package modules.mongo.infrastructure.repositories;

import java.util.List;

import org.bson.Document;

import modules.connections.domain.enums.DbEngineEnum;

import modules.mongo.domain.enums.MongoKeyEnum;
import modules.mongo.infrastructure.components.MongoHttpTunnelComponent;

/**
 * Los cambios del navegador de MongoDB por el tunel HTTP, siempre por _id: update, insert y delete de runCommand.
 */
public final class DocumentsWriterHttpTunnelRepository extends AbstractDocumentsWriterRepository {

    private final MongoHttpTunnelComponent mongoHttpTunnelComponent;

    private DocumentsWriterHttpTunnelRepository(MongoHttpTunnelComponent mongoHttpTunnelComponent) {
        this.mongoHttpTunnelComponent = mongoHttpTunnelComponent;
    }

    public static DocumentsWriterHttpTunnelRepository getInstance(MongoHttpTunnelComponent mongoHttpTunnelComponent) {
        return new DocumentsWriterHttpTunnelRepository(mongoHttpTunnelComponent);
    }

    /**
     * La n de la respuesta de update es la de encontrados (matchedCount en el driver).
     */
    @Override
    public long replaceById(String databaseName, String collectionName, Document document) {
        Document update = new Document("update", collectionName).append("updates", List.of(
            new Document("q", new Document(MongoKeyEnum.ID, document.get(MongoKeyEnum.ID))).append("u", document)
        ));
        return getLong(mongoHttpTunnelComponent.getResponse(update, databaseName).get("n"));
    }

    @Override
    public Object insert(String databaseName, String collectionName, Document document) {
        Document documentWithId = mongoDocumentFormatter.getWithId(document);
        mongoHttpTunnelComponent.getResponse(new Document("insert", collectionName).append("documents", List.of(documentWithId)), databaseName);
        return documentWithId.get(MongoKeyEnum.ID);
    }

    @Override
    public long deleteById(String databaseName, String collectionName, Object id) {
        Document delete = new Document("delete", collectionName).append("deletes", List.of(
            new Document("q", new Document(MongoKeyEnum.ID, id)).append("limit", 1)
        ));
        return getLong(mongoHttpTunnelComponent.getResponse(delete, databaseName).get("n"));
    }

    @Override
    public void moveCollection(String databaseName, String collectionName, String newDatabaseName) {
        mongoHttpTunnelComponent.getResponse(getMoveCollectionCommand(databaseName, collectionName, newDatabaseName), DbEngineEnum.MONGODB_ADMIN_DATABASE);
    }

    private long getLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0;
    }
}
