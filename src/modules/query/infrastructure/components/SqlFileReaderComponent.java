package modules.query.infrastructure.components;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Un fichero .sql leido por trozos en UTF-8 (con o sin BOM). Las IOException suben tal cual hasta el controller
 * (AbstractFxController.getErrorMessage las presenta).
 */
public final class SqlFileReaderComponent implements AutoCloseable {

    private static final int CHUNK_CHARS = 1024 * 1024;
    private static final char UTF8_BOM_CHAR = 0xFEFF;

    private final char[] buffer = new char[CHUNK_CHARS];
    private BufferedReader reader;
    private long sizeBytes;
    private boolean isFirstChunk = true;

    private SqlFileReaderComponent() {
    }

    public static SqlFileReaderComponent getInstance() {
        return new SqlFileReaderComponent();
    }

    /**
     * @throws IOException si el fichero no existe o no se puede leer
     */
    public SqlFileReaderComponent open(Path filePath) throws IOException {
        sizeBytes = Files.size(filePath);
        reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8);
        return this;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    /**
     * El siguiente trozo; null al acabar el fichero.
     */
    public String readChunk() throws IOException {
        int readChars = reader.read(buffer, 0, buffer.length);
        if (readChars == -1) return null;
        String chunk = new String(buffer, 0, readChars);
        if (isFirstChunk && chunk.charAt(0) == UTF8_BOM_CHAR) chunk = chunk.substring(1);
        isFirstChunk = false;
        return chunk;
    }

    @Override
    public void close() throws IOException {
        if (reader != null) reader.close();
    }
}
