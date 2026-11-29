package modules.mongo.infrastructure.repositories;

import java.util.ArrayList;
import java.util.List;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.InsertManyResult;
import com.mongodb.client.result.InsertOneResult;
import com.mongodb.client.result.UpdateResult;

import org.bson.Document;

import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.enums.MongoShellMethodEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;

/**
 * Ejecuta una orden de la consola de MongoDB (ya partida por MongoShellParser) y devuelve su resultado como datos (el
 * texto lo pone MongoShellResultFormatter). Los argumentos JSON los interpreta aqui el driver.
 */
public final class MongoShellRepository extends AbstractMongoShellRepository {

    private final MongoClient mongoClient;

    private MongoShellRepository(MongoClient mongoClient) {
        this.mongoClient = mongoClient;
    }

    public static MongoShellRepository getInstance(MongoClient mongoClient) {
        return new MongoShellRepository(mongoClient);
    }

    @Override
    public Object execute(MongoShellCommandEntity command, String databaseName) {
        MongoDatabase database = mongoClient.getDatabase(databaseName);
        return switch (command.getType()) {
            case MongoShellCommandTypeEnum.SHOW_DATABASES -> mongoClient.listDatabases().into(new ArrayList<>());
            case MongoShellCommandTypeEnum.SHOW_COLLECTIONS -> String.join("\n", database.listCollectionNames().into(new ArrayList<>()));
            case MongoShellCommandTypeEnum.DROP_DATABASE -> {
                database.drop();
                yield new Document("ok", 1).append("dropped", databaseName);
            }
            case MongoShellCommandTypeEnum.RUN_COMMAND -> {
                MongoDatabase target = "adminCommand".equals(command.getName()) ? mongoClient.getDatabase(ADMIN_DATABASE) : database;
                yield target.runCommand(getDocument(command.getArguments(), 0));
            }
            case MongoShellCommandTypeEnum.COLLECTION_METHOD -> executeCollectionMethod(database.getCollection(command.getName()), command);
            default -> throw new IllegalArgumentException(command.getType());
        };
    }

    private Object executeCollectionMethod(MongoCollection<Document> collection, MongoShellCommandEntity command) {
        List<String> arguments = command.getArguments();
        return switch (command.getMethod()) {
            case MongoShellMethodEnum.FIND -> getFind(collection, command);
            case MongoShellMethodEnum.FIND_ONE -> collection.find(getDocument(arguments, 0)).projection(getDocument(arguments, 1)).first();
            case MongoShellMethodEnum.COUNT_DOCUMENTS -> collection.countDocuments(getDocument(arguments, 0));
            case MongoShellMethodEnum.ESTIMATED_DOCUMENT_COUNT -> collection.estimatedDocumentCount();
            case MongoShellMethodEnum.DISTINCT -> {
                List<Object> values = new ArrayList<>();
                collection.distinct(getString(arguments, 0), getDocument(arguments, 1), Object.class).into(values);
                yield values;
            }
            case MongoShellMethodEnum.AGGREGATE -> collection.aggregate(getDocumentList(arguments, 0)).into(new ArrayList<>());
            case MongoShellMethodEnum.INSERT_ONE -> {
                InsertOneResult insertOneResult = collection.insertOne(getDocument(arguments, 0));
                yield new Document("acknowledged", true).append("insertedId", insertOneResult.getInsertedId());
            }
            case MongoShellMethodEnum.INSERT_MANY -> {
                InsertManyResult insertManyResult = collection.insertMany(getDocumentList(arguments, 0));
                yield new Document("acknowledged", true).append("insertedIds", new ArrayList<>(insertManyResult.getInsertedIds().values()));
            }
            case MongoShellMethodEnum.UPDATE_ONE -> getUpdateResult(collection.updateOne(getDocument(arguments, 0), getDocument(arguments, 1)));
            case MongoShellMethodEnum.UPDATE_MANY -> getUpdateResult(collection.updateMany(getDocument(arguments, 0), getDocument(arguments, 1)));
            case MongoShellMethodEnum.REPLACE_ONE -> getUpdateResult(collection.replaceOne(getDocument(arguments, 0), getDocument(arguments, 1)));
            case MongoShellMethodEnum.DELETE_ONE -> getDeleteResult(collection.deleteOne(getDocument(arguments, 0)));
            case MongoShellMethodEnum.DELETE_MANY -> getDeleteResult(collection.deleteMany(getDocument(arguments, 0)));
            case MongoShellMethodEnum.GET_INDEXES -> collection.listIndexes().into(new ArrayList<>());
            case MongoShellMethodEnum.CREATE_INDEX -> {
                Document options = getDocument(arguments, 1);
                IndexOptions indexOptions = new IndexOptions().unique(options.getBoolean("unique", false));
                if (options.getString("name") != null) indexOptions.name(options.getString("name"));
                yield collection.createIndex(getDocument(arguments, 0), indexOptions);
            }
            case MongoShellMethodEnum.DROP_INDEX -> {
                Object index = mongoDocumentFormatter.getParsedValue(getArgument(arguments, 0));
                if (index instanceof Document keys) collection.dropIndex(keys);
                else collection.dropIndex(String.valueOf(index));
                yield new Document("ok", 1);
            }
            case MongoShellMethodEnum.DROP -> {
                collection.drop();
                yield true;
            }
            default -> throw new IllegalArgumentException(command.getMethod());
        };
    }

    /**
     * find(filtro, proyeccion) con .sort() .skip() .limit() .projection(); sin limit, los primeros DEFAULT_FIND_LIMIT.
     */
    private List<Document> getFind(MongoCollection<Document> collection, MongoShellCommandEntity command) {
        FindIterable<Document> findIterable = collection.find(getDocument(command.getArguments(), 0)).projection(getDocument(command.getArguments(), 1));
        int limit = DEFAULT_FIND_LIMIT;
        for (List<String> modifier : command.getModifiers()) {
            String argument = modifier.get(1);
            switch (modifier.getFirst()) {
                case "sort" -> findIterable.sort(mongoDocumentFormatter.getParsedDocument(argument));
                case "skip" -> findIterable.skip(Integer.parseInt(argument.trim()));
                case "limit" -> limit = Math.min(Integer.parseInt(argument.trim()), MAX_RESULTS);
                case "projection" -> findIterable.projection(mongoDocumentFormatter.getParsedDocument(argument));
                default -> throw new IllegalArgumentException(MongoMessageEnum.UNSUPPORTED_MODIFIER_X.formatted(modifier.getFirst()));
            }
        }
        return findIterable.limit(limit).into(new ArrayList<>());
    }

    private Document getUpdateResult(UpdateResult updateResult) {
        Document result = new Document("acknowledged", updateResult.wasAcknowledged())
            .append("matchedCount", updateResult.getMatchedCount())
            .append("modifiedCount", updateResult.getModifiedCount());
        if (updateResult.getUpsertedId() != null) result.append("upsertedId", updateResult.getUpsertedId());
        return result;
    }

    private Document getDeleteResult(DeleteResult deleteResult) {
        return new Document("acknowledged", deleteResult.wasAcknowledged()).append("deletedCount", deleteResult.getDeletedCount());
    }
}
