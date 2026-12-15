package modules.connections.domain.services;

/**
 * Monta lo unico que llega al servidor por SSH para leer un SQLite: la linea de comandos de sqlite3 (solo lleva la ruta
 * del fichero, entre comillas simples) y su entrada estandar (la sentencia). El SQL nunca va en la linea de comandos.
 * Sin E/S.
 */
public final class SqliteSshCommandBuilder {

    private static final String REMOTE_COMMAND_PREFIX = "sqlite3 -readonly -safe -batch -bail -init /dev/null '";
    private static final String VERSION_COMMAND = "sqlite3 -version";
    private static final String STDIN_PREFIX = ".headers on\n.mode quote\n.timeout 5000\n";
    private static final String STDIN_SUFFIX = "\n;\n";
    private static final char NUL = '\0';
    private static final char DEL = 0x7F;
    private static final int MIN_MAJOR = 3;
    private static final int MIN_MINOR = 37;

    private SqliteSshCommandBuilder() {
    }

    public static SqliteSshCommandBuilder getInstance() {
        return new SqliteSshCommandBuilder();
    }

    /**
     * Ruta absoluta del fichero en el servidor: empieza por "/" y no lleva caracteres de control.
     */
    public boolean isValidRemotePath(String remotePath) {
        if (remotePath == null || remotePath.isEmpty()) return false;
        if (remotePath.charAt(0) != '/') return false;
        for (int index = 0; index < remotePath.length(); index++) {
            char character = remotePath.charAt(index);
            if (character < ' ' || character == DEL) return false;
        }
        return true;
    }

    /**
     * La ruta es lo unico variable: va entre comillas simples y cada comilla de la ruta se escapa como '\''.
     */
    public String getRemoteCommand(String remotePath) {
        if (!isValidRemotePath(remotePath)) throw new IllegalArgumentException("invalid remote path");
        return REMOTE_COMMAND_PREFIX + remotePath.replace("'", "'\\''") + "'";
    }

    public String getVersionCommand() {
        return VERSION_COMMAND;
    }

    /**
     * Una sentencia es segura si no lleva NUL y ninguna de sus lineas (cortando por \n y por \r) empieza por "." (un
     * comando de sqlite3 como .shell). Los blancos y caracteres de control del principio de la linea no cuentan.
     */
    public boolean isSafeStatement(String sql) {
        if (sql == null) return false;
        if (sql.indexOf(NUL) >= 0) return false;
        for (String line : sql.split("[\n\r]", -1)) {
            if (isDotLine(line)) return false;
        }
        return true;
    }

    public String getStdin(String statement) {
        if (!isSafeStatement(statement)) throw new IllegalArgumentException("unsafe statement");
        return STDIN_PREFIX + statement + STDIN_SUFFIX;
    }

    /**
     * Salida de "sqlite3 -version": el primer trozo hasta un blanco ("3.45.3 2024-04-15 ...").
     */
    public String getVersion(String versionOutput) {
        if (versionOutput == null) return "";
        String trimmedOutput = versionOutput.strip();
        int blankIndex = 0;
        while (blankIndex < trimmedOutput.length() && !Character.isWhitespace(trimmedOutput.charAt(blankIndex))) {
            blankIndex++;
        }
        return trimmedOutput.substring(0, blankIndex);
    }

    /**
     * mayor.menor >= 3.37; si no se puede leer, false.
     */
    public boolean isSupportedVersion(String version) {
        if (version == null) return false;
        String[] parts = version.split("\\.");
        if (parts.length < 2) return false;
        int major;
        int minor;
        try {
            major = Integer.parseInt(parts[0]);
            minor = Integer.parseInt(parts[1]);
        } catch (NumberFormatException exception) {
            return false;
        }
        if (major != MIN_MAJOR) return major > MIN_MAJOR;
        return minor >= MIN_MINOR;
    }

    private boolean isDotLine(String line) {
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character <= ' ') continue;
            return character == '.';
        }
        return false;
    }
}
