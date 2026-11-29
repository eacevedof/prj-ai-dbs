package modules.files.domain.enums;

import java.util.List;
import java.util.Map;

import modules.connections.domain.enums.DbEngineEnum;

/**
 * Como esta escrito cada fichero de la carpeta: se lee y se vuelve a escribir igual.
 */
public final class FilesFormatEnum {

    public static final String CSV = "csv";
    public static final String JSON_ARRAY = "json-array";
    public static final String JSON_LINES = "json-lines";
    public static final String XLSX = "xlsx";
    public static final String XLS = "xls";
    public static final String ODS = "ods";

    /**
     * Por la extension (las de DbEngineEnum.FILES_EXTENSIONS); un .json que trae un objeto por linea se lee como JSON
     * Lines (se decide al leerlo).
     */
    public static final Map<String, String> FORMATS_BY_EXTENSION = Map.of(
        DbEngineEnum.FILES_EXTENSION_CSV, CSV,
        DbEngineEnum.FILES_EXTENSION_TSV, CSV,
        DbEngineEnum.FILES_EXTENSION_JSON, JSON_ARRAY,
        DbEngineEnum.FILES_EXTENSION_JSONL, JSON_LINES,
        DbEngineEnum.FILES_EXTENSION_NDJSON, JSON_LINES,
        DbEngineEnum.FILES_EXTENSION_XLSX, XLSX,
        DbEngineEnum.FILES_EXTENSION_XLS, XLS,
        DbEngineEnum.FILES_EXTENSION_ODS, ODS
    );

    public static final List<String> JSON_FORMATS = List.of(JSON_ARRAY, JSON_LINES);

    /**
     * Hojas de calculo: un fichero binario con una tabla por hoja (las demas, de texto, son una tabla cada una).
     */
    public static final List<String> SPREADSHEET_FORMATS = List.of(XLSX, XLS, ODS);

    private FilesFormatEnum() {
    }
}
