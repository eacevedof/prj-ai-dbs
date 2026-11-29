package modules.shared.domain.enums;

public final class SharedMessageEnum {

    public static final String FIELDS_VALIDATION_ERRORS = "Fields validation errors";
    public static final String UNEXPECTED_ERROR = "Unexpected error";
    public static final String SQL_ERROR_X_X = "Error Code: {0} - {1}";
    public static final String FILE_X_NOT_FOUND = "File not found: {0}";
    public static final String FILE_X_ACCESS_DENIED = "Access denied to the file: {0}";
    public static final String FILE_ERROR_X_X = "File error ({0}): {1}";

    public static final String MORE_PLACEHOLDERS_THAN_PARAMS_X = "more ? than params in: {0}";
    public static final String MORE_PARAMS_THAN_PLACEHOLDERS_X = "more params than ? in: {0}";

    public static final String COULD_NOT_OPEN_FOLDER_X_X = "could not open folder {0}: {1}";
    public static final String COULD_NOT_LOAD_FONT_X_X = "could not load font {0}: {1}";

    private SharedMessageEnum() {
    }
}
