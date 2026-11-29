package modules.files.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.DbEngineEnum;

import modules.files.domain.enums.FilesFormatEnum;
import modules.files.domain.enums.FilesKeyEnum;
import modules.files.domain.entities.FileTableEntity;
import modules.files.infrastructure.components.JsonTableConverter;
import modules.files.infrastructure.repositories.FilesReaderDiskRepository;
import modules.files.infrastructure.repositories.FilesWriterDiskRepository;
import modules.files.infrastructure.components.JsonLineParseException;

/**
 * Motor "Ficheros": la ruta puede ser una carpeta o un fichero concreto, y un JSON roto dice en que linea.
 */
final class FilesLocationTest extends AbstractTestCase {

    @TempDir
    private Path folder;

    private final FilesReaderDiskRepository filesReaderDiskRepository = FilesReaderDiskRepository.getInstance();
    private final FilesWriterDiskRepository filesWriterDiskRepository = FilesWriterDiskRepository.getInstance();
    private final JsonTableConverter jsonTableConverter = JsonTableConverter.getInstance();

    @Test
    void testAFilePathIsOnlyThatTableAndItsFolderHoldsIt() throws IOException {
        Path usersCsv = Files.writeString(folder.resolve("users.csv"), "id\n1\n", StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("orders.json"), "[]", StandardCharsets.UTF_8);

        List<Map<String, Object>> folderFiles = filesReaderDiskRepository.getDataFiles(folder.toString());
        List<Map<String, Object>> singleFiles = filesReaderDiskRepository.getDataFiles(usersCsv.toString());

        assertEquals(2, folderFiles.size());
        assertEquals(1, singleFiles.size());
        assertEquals("users.csv", singleFiles.getFirst().get(FilesKeyEnum.FILE_NAME));
        assertEquals(folder.toString(), filesReaderDiskRepository.getFolder(usersCsv.toString()));
        assertEquals(folder.toString(), filesReaderDiskRepository.getFolder(folder.toString()));
        assertTrue(filesReaderDiskRepository.isFolderOrDataFile(usersCsv.toString()));
        assertFalse(filesReaderDiskRepository.isFolderOrDataFile(folder.resolve("missing.csv").toString()));
    }

    @Test
    void testBrokenJsonArraySaysTheLineOfTheFailingObject() {
        String brokenJson = "\n[\n    {\"id\": 1},\n    {\"id\": 2, \"name\": \"Bea\"},\n    {\"id\": tru}\n]\n";

        JsonLineParseException jsonLineParseException = assertThrows(
            JsonLineParseException.class, () -> jsonTableConverter.getDocuments(brokenJson, true)
        );

        assertEquals(5, jsonLineParseException.getLineNumber());
        assertTrue(jsonLineParseException.getDetail().contains("tru"));
    }

    @Test
    void testBrokenJsonLinesSaysItsLine() {
        String brokenJsonLines = "{\"id\": 1}\n\n{\"id\": }\n";

        JsonLineParseException jsonLineParseException = assertThrows(
            JsonLineParseException.class, () -> jsonTableConverter.getDocuments(brokenJsonLines, false)
        );

        assertEquals(3, jsonLineParseException.getLineNumber());
    }

    @Test
    void testEveryFilesExtensionHasItsFormat() {
        assertEquals(Set.copyOf(DbEngineEnum.FILES_EXTENSIONS), FilesFormatEnum.FORMATS_BY_EXTENSION.keySet());
    }

    @Test
    void testAFailedSheetWriteLeavesTheFileAndNoTempFile() throws IOException {
        Path brokenXlsx = Files.writeString(folder.resolve("broken.xlsx"), "not a workbook", StandardCharsets.UTF_8);
        FileTableEntity fileTableEntity = FileTableEntity.fromPrimitives(Primitives.of(
            FilesKeyEnum.FILE_FORMAT, FilesFormatEnum.XLSX,
            FilesKeyEnum.SHEET_NAME, "Sheet1",
            FilesKeyEnum.COLUMN_NAMES, List.of("id"),
            FilesKeyEnum.ROWS, List.of()
        ));

        assertThrows(Exception.class, () -> filesWriterDiskRepository.writeSheet(folder.toString(), "broken.xlsx", fileTableEntity));

        assertEquals("not a workbook", Files.readString(brokenXlsx, StandardCharsets.UTF_8));
        try (Stream<Path> paths = Files.list(folder)) {
            assertEquals(List.of(brokenXlsx.getFileName().toString()), paths.map(path -> path.getFileName().toString()).toList());
        }
    }
}
