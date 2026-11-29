package modules.mongo.infrastructure.repositories;

import java.util.List;

import org.bson.Document;

import modules.connections.domain.enums.DbEngineEnum;

import modules.mongo.domain.enums.MongoConfigEnum;
import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;
import modules.mongo.domain.services.MongoDocumentFormatter;

/**
 * La consola de MongoDB: una orden ya partida por MongoShellParser y su resultado como datos (el texto con el formato
 * de mongosh lo pone MongoShellResultFormatter en el servicio). Por el driver (MongoShellRepository) o por el tunel
 * HTTP (MongoShellHttpTunnelRepository), que la pasa a runCommand. Aqui lo comun: leer los argumentos JSON.
 */
public abstract class AbstractMongoShellRepository {

    public static final int DEFAULT_FIND_LIMIT = 50;
    protected static final int MAX_RESULTS = MongoConfigEnum.CONSOLE_MAX_RESULTS;
    protected static final String ADMIN_DATABASE = DbEngineEnum.MONGODB_ADMIN_DATABASE;

    protected final MongoDocumentFormatter mongoDocumentFormatter = MongoDocumentFormatter.getInstance();

    /**
     * El resultado de la orden: show dbs, [name, sizeOnDisk] de cada BD; show collections, los nombres; un metodo de
     * coleccion, lo que da (documentos, un documento o null, un numero, el nombre del indice, true); runCommand y
     * dropDatabase, la respuesta. Un USE no va al servidor y el metodo ya viene validado (MongoShellMethodEnum): los
     * resuelve el servicio.
     * @throws com.mongodb.MongoException con un error del servidor
     * @throws org.bson.json.JsonParseException con un argumento que no es JSON
     * @throws IllegalArgumentException con argumentos que no encajan (mensaje = el motivo)
     */
    public abstract Object execute(MongoShellCommandEntity command, String databaseName);

    /**
     * El argumento index como documento; si no va, uno vacio (find() = todos).
     */
    protected Document getDocument(List<String> arguments, int index) {
        if (index >= arguments.size() || arguments.get(index).isBlank()) return new Document();
        Object value = mongoDocumentFormatter.getParsedValue(arguments.get(index));
        if (value instanceof Document document) return document;
        throw new IllegalArgumentException(MongoMessageEnum.ARGUMENT_X_NOT_A_DOCUMENT.formatted(index + 1, arguments.get(index)));
    }

    @SuppressWarnings("unchecked")
    protected List<Document> getDocumentList(List<String> arguments, int index) {
        Object value = mongoDocumentFormatter.getParsedValue(getArgument(arguments, index));
        if (value instanceof List<?> list && list.stream().allMatch(Document.class::isInstance)) return (List<Document>) list;
        throw new IllegalArgumentException(MongoMessageEnum.ARGUMENT_X_NOT_DOCUMENTS.formatted(index + 1));
    }

    protected String getString(List<String> arguments, int index) {
        Object value = mongoDocumentFormatter.getParsedValue(getArgument(arguments, index));
        if (value instanceof String text) return text;
        throw new IllegalArgumentException(MongoMessageEnum.ARGUMENT_X_NOT_A_STRING.formatted(index + 1));
    }

    protected String getArgument(List<String> arguments, int index) {
        if (index >= arguments.size() || arguments.get(index).isBlank()) throw new IllegalArgumentException(MongoMessageEnum.ARGUMENT_X_MISSING.formatted(index + 1));
        return arguments.get(index);
    }
}
