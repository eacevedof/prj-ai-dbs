package modules.query.application;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import modules.shared.domain.enums.ExceptionEnum;
import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.query.domain.enums.ResultExportCharsetEnum;
import modules.query.domain.enums.ResultExportFormatEnum;
import modules.query.application.exportresult.ExportResultDto;
import modules.query.application.exportresult.ExportResultResultDto;
import modules.query.application.exportresult.ExportResultService;
import modules.query.domain.exceptions.QueryException;

/**
 * "Exportar como..." (repaso DDD 34: antes lo hacian el dialogo y un componente): solo las columnas elegidas, en el
 * charset elegido y con la marca BOM si se pide; el separador de CSV no se recorta.
 */
final class ExportResultServiceTest extends AbstractTestCase {

    @TempDir
    Path tempDir;

    @Test
    void testExportsOnlyTheChosenColumnsWithBomAndUntrimmedSeparator() throws IOException {
        Path filePath = tempDir.resolve("out.csv");

        ExportResultResultDto exportResultResultDto = ExportResultService.getInstance().invoke(getExportResultDto(
            filePath.toString(), List.of(2, 0), ResultExportCharsetEnum.CHARSET_UTF8_BOM
        ));

        byte[] written = Files.readAllBytes(filePath);
        assertEquals(List.of((byte) 0xEF, (byte) 0xBB, (byte) 0xBF), List.of(written[0], written[1], written[2]));
        String content = new String(written, 3, written.length - 3, StandardCharsets.UTF_8);
        assertEquals("c a\n3 1\n\\N 4\n", content);
        assertEquals(2, exportResultResultDto.getRowCount());
        assertEquals(2, exportResultResultDto.getColumnCount());
        assertEquals(filePath.toAbsolutePath().toString(), exportResultResultDto.getFilePath());
    }

    @Test
    void testRejectsMissingColumnsAndFile() {
        QueryException noColumns = assertThrows(QueryException.class, () -> ExportResultService.getInstance().invoke(
            getExportResultDto(tempDir.resolve("x.csv").toString(), List.of(), "UTF-8")
        ));
        QueryException noFile = assertThrows(QueryException.class, () -> ExportResultService.getInstance().invoke(
            getExportResultDto("", List.of(0), "UTF-8")
        ));
        QueryException wrongColumn = assertThrows(QueryException.class, () -> ExportResultService.getInstance().invoke(
            getExportResultDto(tempDir.resolve("x.csv").toString(), List.of(7), "UTF-8")
        ));

        assertEquals(ExceptionEnum.CODE_BAD_REQUEST, noColumns.getCode());
        assertEquals(ExceptionEnum.CODE_BAD_REQUEST, noFile.getCode());
        assertEquals(ExceptionEnum.CODE_BAD_REQUEST, wrongColumn.getCode());
        assertFalse(Files.exists(tempDir.resolve("x.csv")));
    }

    private ExportResultDto getExportResultDto(String filePath, List<Integer> columnIndexes, String charsetLabel) {
        Map<String, Object> options = Primitives.of(
            "fieldsTerminatedBy", " ",
            "enclosedBy", "",
            "escapedBy", "",
            "linesTerminatedBy", "\\n",
            "isHeaderIncluded", true
        );
        return ExportResultDto.fromPrimitives(Primitives.of(
            "filePath", filePath,
            "format", ResultExportFormatEnum.CSV,
            "charsetLabel", charsetLabel,
            "columnNames", List.of("a", "b", "c"),
            "rows", List.of(List.of("1", "2", "3"), Arrays.asList("4", "5", null)),
            "columnIndexes", columnIndexes,
            "options", options
        ));
    }
}
