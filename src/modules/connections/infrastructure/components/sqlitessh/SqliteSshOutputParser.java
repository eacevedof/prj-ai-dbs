package modules.connections.infrastructure.components.sqlitessh;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;

/**
 * Lee la salida de sqlite3 (.headers on, .mode quote) byte a byte y la devuelve como HttpTunnelResult, igual que
 * el tunel HTTP: celdas en bytes y null es NULL. Un registro acaba en salto de linea fuera de comillas.
 */
public final class SqliteSshOutputParser {

    private static final int END_OF_STREAM = -1;
    private static final int NOT_PEEKED = -2;
    private static final int MAX_ERROR_CHARS = 80;
    private static final int MAX_RECORD_BYTES = 400;
    private static final Pattern INTEGER = Pattern.compile("-?\\d+");
    private static final Pattern REAL = Pattern.compile("-?\\d+(\\.\\d*)?([eE][+-]?\\d+)?|-?\\.\\d+([eE][+-]?\\d+)?");

    private enum CellKind { NULL, TEXT, BLOB, INTEGER, REAL }

    private record Cell(CellKind kind, byte[] bytes) {}

    private static final SqliteSshOutputParser INSTANCE = new SqliteSshOutputParser();

    private SqliteSshOutputParser() {
    }

    public static SqliteSshOutputParser getInstance() {
        return INSTANCE;
    }

    public HttpTunnelResult getResult(InputStream stdout, int maxRows) throws IOException, SQLException {
        RecordReader recordReader = new RecordReader(new BufferedInputStream(stdout));
        List<Cell> header = recordReader.readRecord();
        if (header == null) return getResult(List.of(), List.of(), List.of());

        List<String> columnNames = new ArrayList<>();
        for (Cell cell : header) {
            if (cell.kind() != CellKind.TEXT) throw recordReader.getUnexpectedOutput();
            columnNames.add(new String(cell.bytes(), StandardCharsets.UTF_8));
        }

        List<List<Cell>> cellRows = new ArrayList<>();
        while (maxRows <= 0 || cellRows.size() < maxRows) {
            List<Cell> record = recordReader.readRecord();
            if (record == null) break;
            if (record.size() != columnNames.size()) throw recordReader.getUnexpectedOutput();
            cellRows.add(record);
        }
        return getResult(columnNames, getColumnTypes(columnNames.size(), cellRows), cellRows);
    }

    private HttpTunnelResult getResult(List<String> columnNames, List<String> columnTypes, List<List<Cell>> cellRows) {
        List<String> columnTables = new ArrayList<>();
        for (int i = 0; i < columnNames.size(); i++) columnTables.add("");

        List<List<byte[]>> rows = new ArrayList<>();
        for (List<Cell> cellRow : cellRows) {
            List<byte[]> row = new ArrayList<>();
            for (Cell cell : cellRow) row.add(cell.kind() == CellKind.NULL ? null : cell.bytes());
            rows.add(row);
        }

        Map<String, Object> primitives = new HashMap<>();
        primitives.put("columnNames", columnNames);
        primitives.put("columnTypes", columnTypes);
        primitives.put("columnTables", columnTables);
        primitives.put("rows", rows);
        primitives.put("hasResultSet", true);
        primitives.put("affectedRows", 0L);
        primitives.put("insertId", "");
        primitives.put("serverVersion", "");
        return HttpTunnelResult.fromPrimitives(primitives);
    }

    private List<String> getColumnTypes(int columnCount, List<List<Cell>> cellRows) {
        List<String> columnTypes = new ArrayList<>();
        for (int column = 0; column < columnCount; column++) {
            columnTypes.add(getColumnType(column, cellRows));
        }
        return columnTypes;
    }

    private String getColumnType(int column, List<List<Cell>> cellRows) {
        boolean allIntegers = true;
        boolean allNumbers = true;
        boolean allBlobs = true;
        boolean anyValue = false;
        for (List<Cell> cellRow : cellRows) {
            CellKind kind = cellRow.get(column).kind();
            if (kind == CellKind.NULL) continue;
            anyValue = true;
            allIntegers = allIntegers && kind == CellKind.INTEGER;
            allNumbers = allNumbers && (kind == CellKind.INTEGER || kind == CellKind.REAL);
            allBlobs = allBlobs && kind == CellKind.BLOB;
        }
        if (!anyValue) return "varchar";
        if (allIntegers) return "bigint";
        if (allNumbers) return "double";
        if (allBlobs) return "blob";
        return "varchar";
    }

    /** Estado de una lectura: un registro por llamada; solo guarda los primeros bytes del registro para el error. */
    private static final class RecordReader {

        private final InputStream input;
        private final ByteArrayOutputStream recordBytes = new ByteArrayOutputStream();
        private int peeked = NOT_PEEKED;
        private int terminator;

        private RecordReader(InputStream input) {
            this.input = input;
        }

        private List<Cell> readRecord() throws IOException, SQLException {
            recordBytes.reset();
            int first = next();
            if (first == END_OF_STREAM) return null;
            peeked = first;
            recordBytes.reset();

            List<Cell> cells = new ArrayList<>();
            do {
                cells.add(readCell());
            } while (terminator == ',');
            return cells;
        }

        private Cell readCell() throws IOException, SQLException {
            int first = next();
            if (first == '\'') return readQuoted();
            if (first == 'X') return readBlob();
            return readToken(first);
        }

        private Cell readQuoted() throws IOException, SQLException {
            ByteArrayOutputStream value = new ByteArrayOutputStream();
            while (true) {
                int current = next();
                if (current == END_OF_STREAM) throw getUnexpectedOutput();
                if (current != '\'') {
                    value.write(current);
                    continue;
                }
                int following = next();
                if (following == '\'') {
                    value.write('\'');
                    continue;
                }
                setTerminator(following);
                return new Cell(CellKind.TEXT, value.toByteArray());
            }
        }

        private Cell readBlob() throws IOException, SQLException {
            if (next() != '\'') throw getUnexpectedOutput();
            ByteArrayOutputStream value = new ByteArrayOutputStream();
            while (true) {
                int high = next();
                if (high == '\'') break;
                int low = next();
                int highDigit = Character.digit(high, 16);
                int lowDigit = Character.digit(low, 16);
                if (high < 0 || low < 0 || highDigit < 0 || lowDigit < 0) throw getUnexpectedOutput();
                value.write(highDigit * 16 + lowDigit);
            }
            setTerminator(next());
            return new Cell(CellKind.BLOB, value.toByteArray());
        }

        private Cell readToken(int first) throws IOException, SQLException {
            ByteArrayOutputStream value = new ByteArrayOutputStream();
            int current = first;
            while (current != ',' && current != '\n') {
                if (current == END_OF_STREAM) throw getUnexpectedOutput();
                value.write(current);
                current = next();
            }
            setTerminator(current);

            String token = value.toString(StandardCharsets.UTF_8);
            if (token.equals("NULL")) return new Cell(CellKind.NULL, null);
            if (INTEGER.matcher(token).matches()) return new Cell(CellKind.INTEGER, value.toByteArray());
            if (REAL.matcher(token).matches()) return new Cell(CellKind.REAL, value.toByteArray());
            throw getUnexpectedOutput();
        }

        private void setTerminator(int candidate) throws SQLException {
            if (candidate != ',' && candidate != '\n') throw getUnexpectedOutput();
            terminator = candidate;
        }

        private int next() throws IOException {
            int current = peeked;
            peeked = NOT_PEEKED;
            if (current == NOT_PEEKED) current = input.read();
            if (current != END_OF_STREAM && recordBytes.size() < MAX_RECORD_BYTES) recordBytes.write(current);
            return current;
        }

        private SQLException getUnexpectedOutput() {
            String read = recordBytes.toString(StandardCharsets.UTF_8);
            if (read.length() > MAX_ERROR_CHARS) read = read.substring(0, MAX_ERROR_CHARS);
            return new SQLException(__(ConnectionsMessageEnum.SQLITE_SSH_UNEXPECTED_OUTPUT_X, read));
        }
    }
}
