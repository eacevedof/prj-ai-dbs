package modules.aichat.domain.enums;

/**
 * Nombres de las herramientas que el modelo puede pedir (function calling). Son el contrato con OpenAI: el JSON de
 * AiToolsSchemaBuilder y el mapa de herramientas de RunAiToolService usan estas constantes.
 */
public final class AiToolEnum {

    public static final String LIST_CONNECTIONS = "list_connections";
    public static final String LIST_DATABASES = "list_databases";
    public static final String LIST_TABLES = "list_tables";
    public static final String DESCRIBE_TABLE = "describe_table";
    public static final String RUN_SQL = "run_sql";
    public static final String RUN_COMMAND = "run_command";

    private AiToolEnum() {
    }
}
