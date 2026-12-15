package modules.connections.domain.services;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;

/**
 * Convierte el codigo de salida y la salida de error de sqlite3 (ejecutado por SSH) en un mensaje claro para el usuario.
 * Sin E/S.
 */
public final class SqliteSshErrorMapper {

    private static final int EXIT_STATUS_COMMAND_NOT_FOUND = 127;

    private SqliteSshErrorMapper() {
    }

    public static SqliteSshErrorMapper getInstance() {
        return new SqliteSshErrorMapper();
    }

    public String getMessage(int exitStatus, String stderr, String remotePath) {
        String errorOutput = stderr == null ? "" : stderr;
        if (exitStatus == EXIT_STATUS_COMMAND_NOT_FOUND) return __(ConnectionsMessageEnum.SQLITE_SSH_SQLITE3_MISSING);
        if (errorOutput.contains("sqlite3:") && errorOutput.contains("not found")) {
            return __(ConnectionsMessageEnum.SQLITE_SSH_SQLITE3_MISSING);
        }
        if (errorOutput.contains("database is locked")) return __(ConnectionsMessageEnum.SQLITE_SSH_BUSY);
        if (errorOutput.contains("readonly database")) return __(ConnectionsMessageEnum.SQLITE_SSH_READ_ONLY);
        String trimmedError = errorOutput.strip();
        if (trimmedError.isEmpty()) trimmedError = "exit code " + exitStatus;
        return __(ConnectionsMessageEnum.SQLITE_SSH_FAILED_X_FILE_X, trimmedError, remotePath);
    }

    public String getOldVersionMessage(String version) {
        return __(ConnectionsMessageEnum.SQLITE_SSH_VERSION_X_TOO_OLD, version);
    }
}
