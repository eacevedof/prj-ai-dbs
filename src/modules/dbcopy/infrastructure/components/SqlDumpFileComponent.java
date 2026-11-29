package modules.dbcopy.infrastructure.components;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * El fichero .sql de un volcado: se escribe en UTF-8 segun se lee la BD (no se junta en memoria), con buffer. Las
 * IOException suben tal cual hasta el controller (AbstractFxController.getErrorMessage las presenta).
 */
public final class SqlDumpFileComponent implements AutoCloseable {

    private BufferedWriter writer;

    private SqlDumpFileComponent() {
    }

    public static SqlDumpFileComponent getInstance() {
        return new SqlDumpFileComponent();
    }

    /**
     * Crea (o vacia) el fichero, y su carpeta si no existe.
     * @throws IOException si no se puede crear el fichero
     */
    public SqlDumpFileComponent open(Path filePath) throws IOException {
        Path parentDirectory = filePath.toAbsolutePath().getParent();
        if (parentDirectory != null) Files.createDirectories(parentDirectory);
        writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8);
        return this;
    }

    public void write(String text) throws IOException {
        writer.write(text);
    }

    @Override
    public void close() throws IOException {
        if (writer != null) writer.close();
    }
}
