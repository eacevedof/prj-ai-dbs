package modules.query.infrastructure.repositories;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Escribe en disco el fichero de "Exportar como..." (feature 9), ya formateado y codificado por ExportResultService.
 */
public final class ResultExportWriterDiskRepository {

    private ResultExportWriterDiskRepository() {
    }

    public static ResultExportWriterDiskRepository getInstance() {
        return new ResultExportWriterDiskRepository();
    }

    /**
     * Crea o sustituye el fichero.
     * @throws IOException si no se puede escribir
     */
    public void write(Path filePath, byte[] contentBytes) throws IOException {
        Files.write(filePath, contentBytes);
    }
}
