package modules.query.domain.enums;

/**
 * Por que una rejilla no se puede editar contra su tabla (TableEditabilityChecker). Son claves, no textos: el
 * controller las ensena con su frase traducida. NONE = se puede editar.
 */
public final class TableReadOnlyReasonEnum {

    public static final String NONE = "";
    public static final String TABLE_NOT_FOUND = "table_not_found";
    public static final String NO_PRIMARY_KEY = "no_primary_key";
    public static final String REPEATED_COLUMNS = "repeated_columns";
    public static final String NOT_TABLE_COLUMNS = "not_table_columns";
    public static final String PRIMARY_KEY_MISSING = "primary_key_missing";
    public static final String BINARY_PRIMARY_KEY = "binary_primary_key";

    private TableReadOnlyReasonEnum() {
    }
}
