package modules.query.application.exportresult;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

public final class ExportResultResultDto {

    private final String filePath;
    private final int rowCount;
    private final int columnCount;

    private ExportResultResultDto(Map<String, Object> primitives) {
        this.filePath = getTrimmedString(primitives.get("filePath"));
        this.rowCount = getInt(primitives.get("rowCount"));
        this.columnCount = getInt(primitives.get("columnCount"));
    }

    public static ExportResultResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ExportResultResultDto(primitives);
    }

    /**
     * La ruta absoluta del fichero escrito.
     */
    public String getFilePath() {
        return filePath;
    }

    public int getRowCount() {
        return rowCount;
    }

    public int getColumnCount() {
        return columnCount;
    }
}
