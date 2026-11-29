package modules.mongo.infrastructure.repositories;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bson.Document;

import modules.mongo.domain.enums.MongoKeyEnum;
import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.enums.MongoShellMethodEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;
import modules.mongo.infrastructure.components.MongoHttpTunnelComponent;

/**
 * La consola de MongoDB por el tunel HTTP: cada orden de mongosh (ya partida por MongoShellParser) se pasa a su
 * documento de db.runCommand (contrato sqlyog-tunnel-aidbs §5: find, aggregate, insert, update, delete, count...)
 * y el resultado son los mismos datos que por el driver (MongoShellRepository).
 */
public final class MongoShellHttpTunnelRepository extends AbstractMongoShellRepository {

    private final MongoHttpTunnelComponent mongoHttpTunnelComponent;

    private MongoShellHttpTunnelRepository(MongoHttpTunnelComponent mongoHttpTunnelComponent) {
        this.mongoHttpTunnelComponent = mongoHttpTunnelComponent;
    }

    public static MongoShellHttpTunnelRepository getInstance(MongoHttpTunnelComponent mongoHttpTunnelComponent) {
        return new MongoShellHttpTunnelRepository(mongoHttpTunnelComponent);
    }

    @Override
    public Object execute(MongoShellCommandEntity command, String databaseName) {
        return switch (command.getType()) {
            case MongoShellCommandTypeEnum.SHOW_DATABASES -> getResponse(new Document("listDatabases", 1), ADMIN_DATABASE).getList("databases", Document.class, List.of());
            case MongoShellCommandTypeEnum.SHOW_COLLECTIONS -> {
                List<String> names = new ArrayList<>();
                for (Document collection : mongoHttpTunnelComponent.getDocuments(new Document("listCollections", 1).append("nameOnly", true), databaseName)) {
                    names.add(collection.getString("name"));
                }
                yield names;
            }
            case MongoShellCommandTypeEnum.DROP_DATABASE -> {
                mongoHttpTunnelComponent.getResponse(new Document("dropDatabase", 1), databaseName);
                yield new Document("ok", 1).append("dropped", databaseName);
            }
            case MongoShellCommandTypeEnum.RUN_COMMAND -> {
                String targetDatabase = "adminCommand".equals(command.getName()) ? ADMIN_DATABASE : databaseName;
                yield mongoHttpTunnelComponent.getResponse(getDocument(command.getArguments(), 0), targetDatabase);
            }
            case MongoShellCommandTypeEnum.COLLECTION_METHOD -> executeCollectionMethod(command, databaseName);
            default -> throw new IllegalArgumentException(command.getType());
        };
    }

    private Object executeCollectionMethod(MongoShellCommandEntity command, String databaseName) {
        List<String> arguments = command.getArguments();
        String collection = command.getName();
        return switch (command.getMethod()) {
            case MongoShellMethodEnum.FIND -> getDocuments(getFind(command), databaseName);
            case MongoShellMethodEnum.FIND_ONE -> {
                Document find = new Document("find", collection).append("filter", getDocument(arguments, 0)).append("limit", 1);
                Document projection = getDocument(arguments, 1);
                if (!projection.isEmpty()) find.append("projection", projection);
                List<Document> documents = getDocuments(find, databaseName);
                yield documents.isEmpty() ? null : documents.getFirst();
            }
            case MongoShellMethodEnum.COUNT_DOCUMENTS -> getN(getResponse(new Document("count", collection).append("query", getDocument(arguments, 0)), databaseName));
            case MongoShellMethodEnum.ESTIMATED_DOCUMENT_COUNT -> getN(getResponse(new Document("count", collection), databaseName));
            case MongoShellMethodEnum.DISTINCT -> {
                Document distinct = new Document("distinct", collection)
                    .append("key", getString(arguments, 0))
                    .append("query", getDocument(arguments, 1));
                yield getResponse(distinct, databaseName).getList("values", Object.class, List.of());
            }
            case MongoShellMethodEnum.AGGREGATE -> getDocuments(
                new Document("aggregate", collection).append("pipeline", getDocumentList(arguments, 0)).append("cursor", new Document()),
                databaseName
            );
            case MongoShellMethodEnum.INSERT_ONE -> {
                Document document = mongoDocumentFormatter.getWithId(getDocument(arguments, 0));
                getResponse(new Document("insert", collection).append("documents", List.of(document)), databaseName);
                yield new Document("acknowledged", true).append("insertedId", document.get(MongoKeyEnum.ID));
            }
            case MongoShellMethodEnum.INSERT_MANY -> {
                List<Document> documents = new ArrayList<>();
                for (Document document : getDocumentList(arguments, 0)) documents.add(mongoDocumentFormatter.getWithId(document));
                getResponse(new Document("insert", collection).append("documents", documents), databaseName);
                yield new Document("acknowledged", true).append("insertedIds", documents.stream().map(document -> document.get(MongoKeyEnum.ID)).toList());
            }
            case MongoShellMethodEnum.UPDATE_ONE -> getUpdateResult(collection, getDocument(arguments, 0), getOperatorsUpdate(getDocument(arguments, 1)), false, databaseName);
            case MongoShellMethodEnum.UPDATE_MANY -> getUpdateResult(collection, getDocument(arguments, 0), getOperatorsUpdate(getDocument(arguments, 1)), true, databaseName);
            case MongoShellMethodEnum.REPLACE_ONE -> getUpdateResult(collection, getDocument(arguments, 0), getDocument(arguments, 1), false, databaseName);
            case MongoShellMethodEnum.DELETE_ONE -> getDeleteResult(collection, getDocument(arguments, 0), 1, databaseName);
            case MongoShellMethodEnum.DELETE_MANY -> getDeleteResult(collection, getDocument(arguments, 0), 0, databaseName);
            case MongoShellMethodEnum.GET_INDEXES -> getDocuments(new Document("listIndexes", collection), databaseName);
            case MongoShellMethodEnum.CREATE_INDEX -> {
                Document keys = getDocument(arguments, 0);
                Document options = getDocument(arguments, 1);
                String name = options.getString("name") != null ? options.getString("name") : getDefaultIndexName(keys);
                Document index = new Document("key", keys).append("name", name);
                if (options.getBoolean("unique", false)) index.append("unique", true);
                getResponse(new Document("createIndexes", collection).append("indexes", List.of(index)), databaseName);
                yield name;
            }
            case MongoShellMethodEnum.DROP_INDEX -> {
                Object index = mongoDocumentFormatter.getParsedValue(getArgument(arguments, 0));
                getResponse(new Document("dropIndexes", collection).append("index", index instanceof Document keys ? keys : String.valueOf(index)), databaseName);
                yield new Document("ok", 1);
            }
            case MongoShellMethodEnum.DROP -> {
                getResponse(new Document("drop", collection), databaseName);
                yield true;
            }
            default -> throw new IllegalArgumentException(command.getMethod());
        };
    }

    /**
     * find(filtro, proyeccion) con .sort() .skip() .limit() .projection(); sin limit, los primeros DEFAULT_FIND_LIMIT.
     */
    private Document getFind(MongoShellCommandEntity command) {
        Document find = new Document("find", command.getName()).append("filter", getDocument(command.getArguments(), 0));
        Document projection = getDocument(command.getArguments(), 1);
        if (!projection.isEmpty()) find.append("projection", projection);
        int limit = DEFAULT_FIND_LIMIT;
        for (List<String> modifier : command.getModifiers()) {
            String argument = modifier.get(1);
            switch (modifier.getFirst()) {
                case "sort" -> find.append("sort", mongoDocumentFormatter.getParsedDocument(argument));
                case "skip" -> find.append("skip", Integer.parseInt(argument.trim()));
                case "limit" -> limit = Math.min(Integer.parseInt(argument.trim()), MAX_RESULTS);
                case "projection" -> find.append("projection", mongoDocumentFormatter.getParsedDocument(argument));
                default -> throw new IllegalArgumentException(MongoMessageEnum.UNSUPPORTED_MODIFIER_X.formatted(modifier.getFirst()));
            }
        }
        return find.append("limit", limit);
    }

    /**
     * updateOne/updateMany/replaceOne: la respuesta de update trae n (encontrados), nModified y upserted.
     */
    private Document getUpdateResult(String collection, Document filter, Document update, boolean isMulti, String databaseName) {
        Document statement = new Document("q", filter).append("u", update);
        if (isMulti) statement.append("multi", true);
        Document response = getResponse(new Document("update", collection).append("updates", List.of(statement)), databaseName);
        Document result = new Document("acknowledged", true)
            .append("matchedCount", getN(response))
            .append("modifiedCount", response.get("nModified") instanceof Number number ? number.longValue() : 0L);
        List<Document> upserted = response.getList("upserted", Document.class, List.of());
        if (!upserted.isEmpty()) result.append("upsertedId", upserted.getFirst().get(MongoKeyEnum.ID));
        return result;
    }

    /**
     * updateOne/updateMany solo con operadores ($set, $inc...), como el driver (MongoShellRepository): sin esto, el
     * servidor tomaria un documento sin $ como reemplazo. Mismos mensajes que el UpdateFieldNameValidator del driver.
     */
    private Document getOperatorsUpdate(Document update) {
        if (update.isEmpty()) throw new IllegalArgumentException("Invalid BSON document for an update. The document may not be empty.");
        for (String fieldName : update.keySet()) {
            if (!fieldName.startsWith("$")) {
                throw new IllegalArgumentException(String.format("All update operators must start with '$', but '%s' does not", fieldName));
            }
        }
        return update;
    }

    /**
     * limit 1 = deleteOne; 0 = todos los que cumplen el filtro.
     */
    private Document getDeleteResult(String collection, Document filter, int limit, String databaseName) {
        Document response = getResponse(new Document("delete", collection).append("deletes", List.of(new Document("q", filter).append("limit", limit))), databaseName);
        return new Document("acknowledged", true).append("deletedCount", getN(response));
    }

    /**
     * El nombre que pone el driver a un indice sin nombre: campo_1_otro_-1.
     */
    private String getDefaultIndexName(Document keys) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Object> entry : keys.entrySet()) parts.add(entry.getKey() + "_" + entry.getValue());
        return String.join("_", parts);
    }

    private List<Document> getDocuments(Document command, String databaseName) {
        return mongoHttpTunnelComponent.getDocuments(command, databaseName);
    }

    private Document getResponse(Document command, String databaseName) {
        return mongoHttpTunnelComponent.getResponse(command, databaseName);
    }

    private long getN(Document response) {
        return response.get("n") instanceof Number number ? number.longValue() : 0;
    }
}
