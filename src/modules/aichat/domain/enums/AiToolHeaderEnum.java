package modules.aichat.domain.enums;

/**
 * Cabeceras de las tablas de texto que RunAiToolService devuelve al modelo (no son texto de interfaz: no pasan por los
 * .po), y el tipo de objeto de list_tables.
 */
public final class AiToolHeaderEnum {

    public static final String ID = "id";
    public static final String NAME = "name";
    public static final String ENGINE = "engine";
    public static final String PRODUCTION = "production";
    public static final String DEFAULT_DATABASE = "default_database";
    public static final String DATABASE = "database";
    public static final String TYPE = "type";
    public static final String NULLABLE = "nullable";
    public static final String KEY = "key";
    public static final String EXTRA = "extra";

    public static final String KIND_TABLE = "table";
    public static final String KIND_VIEW = "view";

    private AiToolHeaderEnum() {
    }
}
