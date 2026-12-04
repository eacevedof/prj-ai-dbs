package modules.explorer.domain.enums;

/**
 * Los relkind de pg_class que lista el arbol de PostgreSQL (ExplorerReaderPgsqlRepository).
 */
public final class PgsqlRelkindEnum {

    public static final String VIEW = "v";
    public static final String MATERIALIZED_VIEW = "m";
    public static final String FOREIGN_TABLE = "f";

    private PgsqlRelkindEnum() {
    }
}
