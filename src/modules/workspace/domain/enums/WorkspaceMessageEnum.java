package modules.workspace.domain.enums;

public final class WorkspaceMessageEnum {

    public static final String FIELD_IS_REQUIRED_X = "{0} is required";
    public static final String FIELD_X_IS_TOO_LONG = "{0} is too long";
    public static final String UNKNOWN_WORKSPACE_STATE_X = "Unknown workspace state {0}";

    public static final String COULD_NOT_READ_SAVED_FOLDER_X_X = "could not read the saved folder {0}: {1}";
    public static final String COULD_NOT_SAVE_FOLDER_X_X = "could not save the folder {0}: {1}";
    public static final String COULD_NOT_READ_SAVED_FILE_X_X = "could not read the saved file {0}: {1}";
    public static final String COULD_NOT_SAVE_FILE_X_X = "could not save the file {0}: {1}";
    public static final String COULD_NOT_SAVE_QUERY_TABS_X = "could not save the query tabs: {0}";
    public static final String COULD_NOT_READ_QUERY_TABS_X = "could not read the saved query tabs: {0}";
    public static final String COULD_NOT_READ_FILTERS_X = "could not read the saved filters: {0}";
    public static final String COULD_NOT_SAVE_FILTERS_X = "could not save the filters: {0}";

    private WorkspaceMessageEnum() {
    }
}
