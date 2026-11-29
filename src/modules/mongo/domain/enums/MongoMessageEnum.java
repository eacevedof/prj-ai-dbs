package modules.mongo.domain.enums;

public final class MongoMessageEnum {

    public static final String FIELD_IS_REQUIRED_X = "{0} is required";
    public static final String COULD_NOT_READ_X_X = "Could not read {0}: {1}";
    public static final String COULD_NOT_SAVE_X_X = "Could not save in {0}: {1}";
    public static final String INVALID_JSON_X_X = "Invalid JSON in {0}: {1}";
    public static final String DOCUMENT_WITHOUT_ID = "The document has no _id: use New to insert it";
    public static final String NEW_AND_DELETE_TOGETHER = "A document cannot be inserted and deleted at once (isNew and isDelete)";
    public static final String DOCUMENT_X_NOT_FOUND = "Document {0} not found (deleted or its _id changed)";
    public static final String NOTHING_TO_EXECUTE = "Nothing to execute";
    public static final String UNKNOWN_COMMAND_X = "Unknown command: {0}";
    public static final String UNKNOWN_METHOD_X = "Unsupported method {0} ({1})";
    public static final String WRONG_ARGUMENTS_X = "Wrong arguments for {0}";
    // el detalle de WRONG_ARGUMENTS_X que da el repositorio de la consola (sin traducir, como los errores del driver)
    public static final String ARGUMENT_X_MISSING = "argument %d is missing";
    public static final String ARGUMENT_X_NOT_A_DOCUMENT = "argument %d is not a document: %s";
    public static final String ARGUMENT_X_NOT_DOCUMENTS = "argument %d is not an array of documents";
    public static final String ARGUMENT_X_NOT_A_STRING = "argument %d is not a string";
    public static final String UNSUPPORTED_MODIFIER_X = "unsupported modifier %s";
    public static final String PRODUCTION_X_CONFIRM_X = "Production connection {0}: confirm before running {1}";
    public static final String INVALID_DATABASE_NAME_X = "Invalid database name {0}: no spaces, dots, slashes, quotes or $*<>:|?, up to 63 characters";
    public static final String SYSTEM_DATABASE_X_NOT_RENAMABLE = "{0} is a system database of the server: it cannot be renamed";
    public static final String SAME_DATABASE_NAME_X = "The new name is the same as the current one: {0}";
    public static final String DATABASE_X_ALREADY_EXISTS = "Database {0} already exists";
    public static final String DATABASE_X_HAS_NO_COLLECTIONS = "Database {0} has no collections to move";
    public static final String RENAME_X_TO_X_STOPPED_AFTER_X_X = "Renaming {0} to {1} stopped after moving {2} collection(s); the rest stay in {0}: {3}";

    public static final String EMPTY_COMMAND = "empty";
    public static final String RUN_COMMAND_ONE_DOCUMENT = "runCommand expects one document";
    public static final String UNEXPECTED_X = "unexpected: {0}";
    public static final String UNBALANCED_BRACKETS = "unbalanced brackets";
    public static final String UNCLOSED_STRING = "unclosed string";

    private MongoMessageEnum() {
    }
}
