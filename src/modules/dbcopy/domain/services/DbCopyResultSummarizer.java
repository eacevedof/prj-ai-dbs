package modules.dbcopy.domain.services;

import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getBool;

import modules.dbcopy.domain.enums.DbCopyKeyEnum;

/**
 * El resumen objeto a objeto de copiar BD (MySQL y entre motores) y del volcado SQL: la fila de cada objeto y los
 * totales (cuantos fueron bien y cuantas filas).
 */
public final class DbCopyResultSummarizer {

    private DbCopyResultSummarizer() {
    }

    public static DbCopyResultSummarizer getInstance() {
        return new DbCopyResultSummarizer();
    }

    /**
     * [object_type, object_name, is_ok, copied_rows, message].
     */
    public Map<String, Object> getObjectResult(String objectType, String objectName, boolean isOk, long copiedRows, String message) {
        return Primitives.of(
            DbCopyKeyEnum.OBJECT_TYPE, objectType,
            DbCopyKeyEnum.OBJECT_NAME, objectName,
            DbCopyKeyEnum.IS_OK, isOk,
            DbCopyKeyEnum.COPIED_ROWS, copiedRows,
            DbCopyKeyEnum.MESSAGE, message
        );
    }

    public int getOkCount(List<Map<String, Object>> objectResults) {
        return (int) objectResults.stream().filter(objectResult -> getBool(objectResult.get(DbCopyKeyEnum.IS_OK))).count();
    }

    public long getCopiedRows(List<Map<String, Object>> objectResults) {
        return objectResults.stream().mapToLong(objectResult -> (long) objectResult.get(DbCopyKeyEnum.COPIED_ROWS)).sum();
    }
}
