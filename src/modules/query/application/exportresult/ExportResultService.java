package modules.query.application.exportresult;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.query.domain.enums.QueryMessageEnum;
import modules.query.domain.enums.ResultExportCharsetEnum;
import modules.query.domain.enums.ResultExportFormatEnum;
import modules.query.domain.entities.ResultExportOptionsEntity;
import modules.query.domain.services.ResultExportFormatter;
import modules.query.infrastructure.repositories.ResultExportWriterDiskRepository;
import modules.query.domain.exceptions.QueryException;

/**
 * "Exportar como..." de la rejilla (feature 9), como el Export As de SQLyog: se queda con las columnas elegidas, da
 * formato con ResultExportFormatter (CSV, JSON, XML, HTML, Excel XML o SQL), lo codifica en el juego de caracteres
 * elegido ("UTF-8 (BOM, Excel)" pone la marca EF BB BF delante) y lo escribe en disco.
 */
public final class ExportResultService {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private final ResultExportFormatter resultExportFormatter;
    private final ResultExportWriterDiskRepository resultExportWriterDiskRepository;
    private ExportResultDto exportResultDto;

    private ExportResultService() {
        this.resultExportFormatter = ResultExportFormatter.getInstance();
        this.resultExportWriterDiskRepository = ResultExportWriterDiskRepository.getInstance();
    }

    public static ExportResultService getInstance() {
        return new ExportResultService();
    }

    /**
     * @throws QueryException si falta el fichero o los campos, o el formato o la ruta no son validos
     * @throws IOException si no se puede escribir el fichero
     */
    public ExportResultResultDto invoke(ExportResultDto exportResultDto) throws IOException {
        this.exportResultDto = exportResultDto;
        failIfWrongInput();
        Path filePath = tryToGetFilePathOrFail(exportResultDto.getFilePath());

        List<String> exportColumnNames = new ArrayList<>();
        for (int columnIndex : exportResultDto.getColumnIndexes()) exportColumnNames.add(exportResultDto.getColumnNames().get(columnIndex));
        List<List<String>> exportRows = getExportRows();
        Charset charset = ResultExportCharsetEnum.CHARSETS_BY_LABEL.getOrDefault(exportResultDto.getCharsetLabel(), StandardCharsets.UTF_8);

        Map<String, Object> optionPrimitives = new HashMap<>(exportResultDto.getOptions());
        // el nombre que va en la cabecera de XML/HTML/Excel: UTF-8 tambien con BOM
        optionPrimitives.put("charset", charset.name());
        optionPrimitives.put("createTableSql", exportResultDto.getCreateTableSql());
        String content = resultExportFormatter.getFormatted(
            exportResultDto.getFormat(), exportColumnNames, exportRows, ResultExportOptionsEntity.fromPrimitives(optionPrimitives)
        );
        resultExportWriterDiskRepository.write(filePath, getContentBytes(content, charset));
        return ExportResultResultDto.fromPrimitives(Primitives.of(
            "filePath", filePath.toString(),
            "rowCount", exportRows.size(),
            "columnCount", exportColumnNames.size()
        ));
    }

    /**
     * Cada fila solo con las columnas elegidas; una fila mas corta que la cabecera da NULL en lo que le falta.
     */
    private List<List<String>> getExportRows() {
        List<List<String>> exportRows = new ArrayList<>();
        for (List<String> row : exportResultDto.getRows()) {
            List<String> values = new ArrayList<>();
            for (int columnIndex : exportResultDto.getColumnIndexes()) values.add(columnIndex < row.size() ? row.get(columnIndex) : null);
            exportRows.add(values);
        }
        return exportRows;
    }

    private byte[] getContentBytes(String content, Charset charset) {
        byte[] contentBytes = content.getBytes(charset);
        if (!ResultExportCharsetEnum.CHARSET_UTF8_BOM.equals(exportResultDto.getCharsetLabel())) return contentBytes;
        byte[] withBom = new byte[UTF8_BOM.length + contentBytes.length];
        System.arraycopy(UTF8_BOM, 0, withBom, 0, UTF8_BOM.length);
        System.arraycopy(contentBytes, 0, withBom, UTF8_BOM.length, contentBytes.length);
        return withBom;
    }

    /**
     * @throws QueryException si la ruta no es valida en este sistema (caracteres prohibidos)
     */
    private Path tryToGetFilePathOrFail(String filePath) {
        try {
            return Path.of(filePath).toAbsolutePath();
        }
        catch (InvalidPathException e) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.CANNOT_WRITE_X_X, filePath, e.getMessage()));
        }
    }

    /**
     * @throws QueryException
     */
    private void failIfWrongInput() {
        if (exportResultDto.getFilePath().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "filePath"));
        }
        if (!ResultExportFormatEnum.VALUES.contains(exportResultDto.getFormat())) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.UNKNOWN_EXPORT_FORMAT_X, exportResultDto.getFormat()));
        }
        if (exportResultDto.getColumnIndexes().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "columnIndexes"));
        }
        int columnCount = exportResultDto.getColumnNames().size();
        for (int columnIndex : exportResultDto.getColumnIndexes()) {
            if (columnIndex < 0 || columnIndex >= columnCount) {
                throw QueryException.badRequestCustom(__(QueryMessageEnum.UNKNOWN_EXPORT_COLUMN_X, columnIndex));
            }
        }
    }
}
