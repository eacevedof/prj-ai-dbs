package modules.mongo.domain.services;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Un nombre de BD de MongoDB que se puede crear: sin espacios, puntos, barras, comillas ni $*&lt;&gt;:|?, hasta 63
 * caracteres. Las BD del propio servidor (admin, local, config) no se renombran.
 */
public final class MongoDatabaseNameValidator {

    private static final Pattern DATABASE_NAME_PATTERN = Pattern.compile("[^/\\\\. \"$*<>:|?]{1,63}");
    private static final List<String> SYSTEM_DATABASES = List.of("admin", "local", "config");

    private MongoDatabaseNameValidator() {
    }

    public static MongoDatabaseNameValidator getInstance() {
        return new MongoDatabaseNameValidator();
    }

    public boolean isValid(String databaseName) {
        return databaseName != null && DATABASE_NAME_PATTERN.matcher(databaseName).matches();
    }

    public boolean isSystemDatabase(String databaseName) {
        return SYSTEM_DATABASES.contains(databaseName);
    }
}
