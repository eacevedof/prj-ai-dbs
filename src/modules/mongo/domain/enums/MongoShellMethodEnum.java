package modules.mongo.domain.enums;

import java.util.List;

/**
 * Los metodos de coleccion que entiende la consola de MongoDB (db.&lt;coleccion&gt;.&lt;metodo&gt;(...)). La lista de
 * soportados vive solo aqui: el servicio valida con ella y los repositorios ejecutan estos.
 */
public final class MongoShellMethodEnum {

    public static final String FIND = "find";
    public static final String FIND_ONE = "findOne";
    public static final String COUNT_DOCUMENTS = "countDocuments";
    public static final String ESTIMATED_DOCUMENT_COUNT = "estimatedDocumentCount";
    public static final String DISTINCT = "distinct";
    public static final String AGGREGATE = "aggregate";
    public static final String INSERT_ONE = "insertOne";
    public static final String INSERT_MANY = "insertMany";
    public static final String UPDATE_ONE = "updateOne";
    public static final String UPDATE_MANY = "updateMany";
    public static final String REPLACE_ONE = "replaceOne";
    public static final String DELETE_ONE = "deleteOne";
    public static final String DELETE_MANY = "deleteMany";
    public static final String GET_INDEXES = "getIndexes";
    public static final String CREATE_INDEX = "createIndex";
    public static final String DROP_INDEX = "dropIndex";
    public static final String DROP = "drop";

    public static final List<String> VALUES = List.of(
        FIND, FIND_ONE, COUNT_DOCUMENTS, ESTIMATED_DOCUMENT_COUNT, DISTINCT, AGGREGATE, INSERT_ONE, INSERT_MANY, UPDATE_ONE,
        UPDATE_MANY, REPLACE_ONE, DELETE_ONE, DELETE_MANY, GET_INDEXES, CREATE_INDEX, DROP_INDEX, DROP
    );

    // los que devuelven documentos de un cursor: la consola los ensena uno tras otro con el recuento
    public static final List<String> CURSOR_METHODS = List.of(FIND, AGGREGATE, GET_INDEXES);

    private MongoShellMethodEnum() {
    }
}
