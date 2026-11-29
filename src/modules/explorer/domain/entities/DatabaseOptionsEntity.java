package modules.explorer.domain.entities;

import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Las opciones de una BD MySQL/MariaDB que cambia un ALTER DATABASE. Cada servidor da las suyas: ENCRYPTION es de
 * MySQL 8, READ ONLY de MySQL 8.0.22+ y COMMENT de MariaDB 10.5+; las que no da llevan su isXSupported a false y no
 * se escriben nunca.
 */
public record DatabaseOptionsEntity(
    String databaseName,
    String characterSet,
    String collation,
    boolean isEncryptionSupported,
    boolean isEncrypted,
    boolean isReadOnlySupported,
    boolean isReadOnly,
    boolean isCommentSupported,
    String comment
) {

    /**
     * Lo de toPrimitives(): asi viaja la BD en los DTO.
     */
    public static DatabaseOptionsEntity fromPrimitives(Map<String, Object> primitives) {
        return new DatabaseOptionsEntity(
            getUntrimmedString(primitives.get("databaseName")),
            getUntrimmedString(primitives.get("characterSet")),
            getUntrimmedString(primitives.get("collation")),
            getBool(primitives.get("isEncryptionSupported")),
            getBool(primitives.get("isEncrypted")),
            getBool(primitives.get("isReadOnlySupported")),
            getBool(primitives.get("isReadOnly")),
            getBool(primitives.get("isCommentSupported")),
            getUntrimmedString(primitives.get("comment"))
        );
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "databaseName", databaseName,
            "characterSet", characterSet,
            "collation", collation,
            "isEncryptionSupported", isEncryptionSupported,
            "isEncrypted", isEncrypted,
            "isReadOnlySupported", isReadOnlySupported,
            "isReadOnly", isReadOnly,
            "isCommentSupported", isCommentSupported,
            "comment", comment
        );
    }

    /**
     * La misma BD con lo editado; lo que el servidor no soporta se queda como estaba.
     */
    public DatabaseOptionsEntity withEdited(String characterSet, String collation, boolean isEncrypted, boolean isReadOnly, String comment) {
        return new DatabaseOptionsEntity(
            databaseName,
            characterSet,
            collation,
            isEncryptionSupported,
            isEncryptionSupported ? isEncrypted : this.isEncrypted,
            isReadOnlySupported,
            isReadOnlySupported ? isReadOnly : this.isReadOnly,
            isCommentSupported,
            isCommentSupported ? comment : this.comment
        );
    }
}
