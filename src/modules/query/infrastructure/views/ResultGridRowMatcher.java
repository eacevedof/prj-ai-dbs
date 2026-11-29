package modules.query.infrastructure.views;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import modules.query.domain.enums.GridFilterOperatorEnum;

/**
 * Como compara ResultGridPane las celdas al ordenar, al buscar y en el filtro del menu, sobre las filas cargadas: los
 * numeros por su valor y el resto como texto sin distinguir mayusculas.
 */
final class ResultGridRowMatcher {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d+(\\.\\d+)?([eE][-+]?\\d+)?");

    boolean isColumnMatch(String cellValue, String operator, String value) {
        if (value == null) {
            boolean isNullMatch = GridFilterOperatorEnum.EQUAL.equals(operator) || GridFilterOperatorEnum.LIKE.equals(operator);
            return isNullMatch == (cellValue == null);
        }
        if (cellValue == null) return false;
        boolean isContained = cellValue.toLowerCase(Locale.ROOT).contains(value.toLowerCase(Locale.ROOT));
        return switch (operator) {
            case GridFilterOperatorEnum.EQUAL -> compareCellValues(cellValue, value) == 0;
            case GridFilterOperatorEnum.NOT_EQUAL -> compareCellValues(cellValue, value) != 0;
            case GridFilterOperatorEnum.LIKE -> isContained;
            case GridFilterOperatorEnum.NOT_LIKE -> !isContained;
            case GridFilterOperatorEnum.GREATER -> compareCellValues(cellValue, value) > 0;
            case GridFilterOperatorEnum.LESS -> compareCellValues(cellValue, value) < 0;
            default -> true;
        };
    }

    boolean isRowContaining(List<String> row, String needle) {
        for (String value : row) {
            String text = value == null ? "null" : value.toLowerCase(Locale.ROOT);
            if (text.contains(needle)) return true;
        }
        return false;
    }

    /**
     * Orden de una columna: NULL primero, dos numeros por su valor ("9" antes que "10") y el resto como texto sin
     * distinguir mayusculas (las fechas de MySQL ya ordenan bien como texto).
     */
    int compareCellValues(String leftValue, String rightValue) {
        if (leftValue == null || rightValue == null) {
            return leftValue == null ? (rightValue == null ? 0 : -1) : 1;
        }
        if (NUMBER_PATTERN.matcher(leftValue).matches() && NUMBER_PATTERN.matcher(rightValue).matches()) {
            return new BigDecimal(leftValue).compareTo(new BigDecimal(rightValue));
        }
        return String.CASE_INSENSITIVE_ORDER.compare(leftValue, rightValue);
    }
}
