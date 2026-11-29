package modules.mongo.infrastructure.repositories;

import org.bson.Document;

import modules.mongo.domain.services.MongoDocumentFormatter;

/**
 * Los cambios del navegador de MongoDB por _id, por el driver (DocumentsWriterMongoRepository) o por el tunel HTTP
 * (DocumentsWriterHttpTunnelRepository). Lo elige MongoRepositoryFactory segun la conexion.
 */
public abstract class AbstractDocumentsWriterRepository {

    protected final MongoDocumentFormatter mongoDocumentFormatter = MongoDocumentFormatter.getInstance();

    /**
     * Reemplaza el documento con ese _id. Devuelve los encontrados (0 = ya no existe).
     */
    public abstract long replaceById(String databaseName, String collectionName, Document document);

    /**
     * Inserta el documento; si no trae _id se le pone un ObjectId nuevo. Devuelve el _id.
     */
    public abstract Object insert(String databaseName, String collectionName, Document document);

    public abstract long deleteById(String databaseName, String collectionName, Object id);

    /**
     * Pasa la coleccion (datos e indices) a otra BD con el mismo nombre: renameCollection contra admin, que entre BDs
     * copia y borra la original. Es lo que usa "Renombrar BD" (MongoDB no tiene renameDatabase).
     */
    public abstract void moveCollection(String databaseName, String collectionName, String newDatabaseName);

    protected Document getMoveCollectionCommand(String databaseName, String collectionName, String newDatabaseName) {
        return new Document("renameCollection", databaseName + "." + collectionName).append("to", newDatabaseName + "." + collectionName);
    }
}
