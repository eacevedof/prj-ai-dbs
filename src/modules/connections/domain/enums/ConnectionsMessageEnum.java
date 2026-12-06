package modules.connections.domain.enums;

public final class ConnectionsMessageEnum {

    public static final String FIELD_IS_REQUIRED = "field is required";
    public static final String FIELD_IS_REQUIRED_X = "{0} is required";
    public static final String MAX_LENGTH_IS_X = "max length is {0}";
    public static final String ALLOWED_VALUES_ARE_X = "allowed values are {0}";
    public static final String VALUE_BETWEEN_X_AND_X = "value must be between {0} and {1}";
    public static final String INVALID_COLOR_X = "invalid color, expected format {0}";
    public static final String INVALID_PATH_X = "invalid path: it can not contain {0} or control characters";
    public static final String CONNECTION_X_NOT_FOUND = "Connection {0} not found";
    public static final String CONNECTION_NAME_X_ALREADY_EXISTS = "Connection name {0} already exists";
    public static final String CONNECTION_X_FAILED_X = "Connection {0} failed: {1}";
    public static final String CONNECTION_X_OK_SERVER_X = "Connection {0} OK. Server: {1}";
    public static final String SQLITE_FOLDER_X_NEW_FILE_ON_SAVE = "{0} is a folder: an empty .sqlite file will be created in it when the connection is saved";
    public static final String COPY_OF_X = "{0} (copy)";
    public static final String SSH_PASSWORD_OR_KEY_REQUIRED = "an SSH password or a private key is required";
    public static final String SSH_TUNNEL_FAILED_X = "SSH tunnel failed: {0}";
    public static final String HTTP_TUNNEL_FAILED_X = "HTTP tunnel failed: {0}";
    public static final String HTTP_TUNNEL_X = "(HTTP tunnel {0})";
    public static final String SERVER_X_HTTP_TUNNEL_X = "{0} (HTTP tunnel {1})";
    public static final String HTTP_URL_INVALID = "must start with http:// or https://";
    public static final String ONLY_ONE_TUNNEL = "use either the SSH tunnel or the HTTP tunnel, not both";
    public static final String SQLITE_SSH_PATH_INVALID = "must be the absolute path of the file on the SSH server: it starts with / and has no control characters";
    public static final String SQLITE_SSH_NO_DOT_LINES = "SQLite over SSH does not accept lines starting with a dot";
    public static final String SQLITE_SSH_SQLITE3_MISSING = "The server has no sqlite3 in the PATH of the SSH user: install it or use another access";
    public static final String SQLITE_SSH_BUSY = "the database is busy, try again";
    public static final String SQLITE_SSH_READ_ONLY = "SQLite over SSH is read-only in this version";
    public static final String SQLITE_SSH_VERSION_X_TOO_OLD = "sqlite3 3.37 or later is required (found {0})";
    public static final String SQLITE_SSH_FAILED_X_FILE_X = "sqlite3: {0} (file: {1})";
    public static final String SQLITE_SSH_UNEXPECTED_OUTPUT_X = "unexpected sqlite3 output: {0}";
    public static final String SQLITE_FILE_X_NOT_FOUND = "SQLite file not found: {0}";
    public static final String SQLITE_PATH_X_IS_A_FOLDER = "{0} is a folder, not a SQLite file";
    public static final String NO_TUNNEL_FOR_FILES = "a files connection reads a local folder: no SSH or HTTP tunnel";
    public static final String FILES_FOLDER_X_NOT_FOUND = "Folder or data file not found: {0}";
    public static final String FILES_FOLDER_X_WITH_X_FILES = "Folder {0}: {1} CSV or JSON file(s)";
    public static final String FILES_FILE_X_OK = "File {0}: one table";
    public static final String HTTP_TUNNEL_NOT_FOR_X = "the HTTP tunnel (SQLyog PHP) does not support {0}";
    public static final String MONGODB_URI_WITHOUT_CREDENTIALS = "write user and password in their own fields, not in the connection string";
    public static final String MONGODB_URI_WITHOUT_SSH = "a connection string brings its own hosts: it cannot go through the SSH tunnel";
    public static final String MONGODB_URI_WITHOUT_HTTP = "a connection string brings its own hosts: it cannot go through the HTTP tunnel (it takes host and port)";

    private ConnectionsMessageEnum() {
    }
}
