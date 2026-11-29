package modules.mongo.infrastructure.repositories;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;

import org.bson.Document;

import modules.connections.domain.enums.DbEngineEnum;

import modules.mongo.domain.enums.MongoKeyEnum;

/**
 * Los cambios del navegador de MongoDB, siempre por _id: guardar (reemplazar) un documento, insertar uno nuevo y
 * borrar uno.
 */
public final class DocumentsWriterMongoRepository extends AbstractDocumentsWriterRepository {

    private final MongoClient mongoClient;

    private DocumentsWriterMongoRepository(MongoClient mongoClient) {
        this.mongoClient = mongoClient;
    }

    public static DocumentsWriterMongoRepository getInstance(MongoClient mongoClient) {
        return new DocumentsWriterMongoRepository(mongoClient);
    }

    /**
     * Reemplaza el documento con ese _id. Devuelve los encontrados (0 = ya no existe).
     */
    @Override
    public long replaceById(String databaseName, String collectionName, Document document) {
        UpdateResult updateResult = getCollection(databaseName, collectionName).replaceOne(Filters.eq(MongoKeyEnum.ID, document.get(MongoKeyEnum.ID)), document);
        return updateResult.getMatchedCount();
    }

    /**
     * Inserta el documento; si no trae _id se le pone un ObjectId nuevo. Devuelve el _id.
     */
    @Override
    public Object insert(String databaseName, String collectionName, Document document) {
        Document documentWithId = mongoDocumentFormatter.getWithId(document);
        getCollection(databaseName, collectionName).insertOne(documentWithId);
        return documentWithId.get(MongoKeyEnum.ID);
    }

    @Override
    public long deleteById(String databaseName, String collectionName, Object id) {
        DeleteResult deleteResult = getCollection(databaseName, collectionName).deleteOne(Filters.eq(MongoKeyEnum.ID, id));
        return deleteResult.getDeletedCount();
    }

    @Override
    public void moveCollection(String databaseName, String collectionName, String newDatabaseName) {
        mongoClient.getDatabase(DbEngineEnum.MONGODB_ADMIN_DATABASE).runCommand(getMoveCollectionCommand(databaseName, collectionName, newDatabaseName));
    }

    private MongoCollection<Document> getCollection(String databaseName, String collectionName) {
        return mongoClient.getDatabase(databaseName).getCollection(collectionName);
    }
}
