package modules.explorer.domain.enums;

/**
 * Las cifras del explorador en un solo sitio.
 */
public final class ExplorerConfigEnum {

    // cuantos nombres se ensenan en una confirmacion antes de resumir el resto en "... y N mas"
    public static final int NAMES_PREVIEW_LIMIT = 20;

    // columnas y valores de information_schema.SCHEMATA de MySQL/MariaDB (DatabaseOptionsReaderMysqlRepository)
    public static final String SCHEMATA_DEFAULT_ENCRYPTION = "DEFAULT_ENCRYPTION";
    public static final String SCHEMATA_COMMENT = "SCHEMA_COMMENT";
    public static final String SCHEMATA_ENCRYPTION_ON = "YES";
    // en las opciones de la BD, ya en mayusculas y sin espacios
    public static final String READ_ONLY_OPTION_ON = "READONLY=1";

    private ExplorerConfigEnum() {
    }
}
