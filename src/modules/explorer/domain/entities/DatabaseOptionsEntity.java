package modules.explorer.domain.entities;

import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

/**
 * Las opciones de una BD que cambia el "Alter Database". Cada motor y cada servidor da las suyas, y las que no da
 * llevan su isXSupported a false y no se escriben nunca: MySQL/MariaDB juego de caracteres y cotejamiento, ENCRYPTION
 * (MySQL 8), READ ONLY (MySQL 8.0.22+) y COMMENT (MariaDB 10.5+); PostgreSQL (la "BD" es un esquema) propietario y
 * comentario; SQL Server cotejamiento y solo lectura.
 */
public record DatabaseOptionsEntity(
    String databaseName,
    boolean isCharacterSetSupported,
    String characterSet,
    boolean isCollationSupported,
    String collation,
    boolean isEncryptionSupported,
    boolean isEncrypted,
    boolean isReadOnlySupported,
    boolean isReadOnly,
    boolean isCommentSupported,
    String comment,
    boolean isOwnerSupported,
    String owner
) {

    /**
     * Lo de toPrimitives(): asi viaja la BD en los DTO.
     */
    public static DatabaseOptionsEntity fromPrimitives(Map<String, Object> primitives) {
        return new DatabaseOptionsEntity(
            getTrimmedString(primitives.get(ExplorerKeyEnum.DB_NAME)),
            getBool(primitives.get(ExplorerKeyEnum.IS_CHARACTER_SET_SUPPORTED)),
            getTrimmedString(primitives.get(ExplorerKeyEnum.CHARACTER_SET)),
            getBool(primitives.get(ExplorerKeyEnum.IS_COLLATION_SUPPORTED)),
            getTrimmedString(primitives.get(ExplorerKeyEnum.COLLATION)),
            getBool(primitives.get(ExplorerKeyEnum.IS_ENCRYPTION_SUPPORTED)),
            getBool(primitives.get(ExplorerKeyEnum.IS_ENCRYPTED)),
            getBool(primitives.get(ExplorerKeyEnum.IS_READ_ONLY_SUPPORTED)),
            getBool(primitives.get(ExplorerKeyEnum.IS_READ_ONLY)),
            getBool(primitives.get(ExplorerKeyEnum.IS_COMMENT_SUPPORTED)),
            // sin recortar a proposito: asi se compara con el original tal cual (un comentario cambia aunque solo sea un espacio)
            getUntrimmedString(primitives.get(ExplorerKeyEnum.COMMENT)),
            getBool(primitives.get(ExplorerKeyEnum.IS_OWNER_SUPPORTED)),
            getTrimmedString(primitives.get(ExplorerKeyEnum.OWNER))
        );
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            ExplorerKeyEnum.DB_NAME, databaseName,
            ExplorerKeyEnum.IS_CHARACTER_SET_SUPPORTED, isCharacterSetSupported,
            ExplorerKeyEnum.CHARACTER_SET, characterSet,
            ExplorerKeyEnum.IS_COLLATION_SUPPORTED, isCollationSupported,
            ExplorerKeyEnum.COLLATION, collation,
            ExplorerKeyEnum.IS_ENCRYPTION_SUPPORTED, isEncryptionSupported,
            ExplorerKeyEnum.IS_ENCRYPTED, isEncrypted,
            ExplorerKeyEnum.IS_READ_ONLY_SUPPORTED, isReadOnlySupported,
            ExplorerKeyEnum.IS_READ_ONLY, isReadOnly,
            ExplorerKeyEnum.IS_COMMENT_SUPPORTED, isCommentSupported,
            ExplorerKeyEnum.COMMENT, comment,
            ExplorerKeyEnum.IS_OWNER_SUPPORTED, isOwnerSupported,
            ExplorerKeyEnum.OWNER, owner
        );
    }

    /**
     * La misma BD con lo editado; lo que el servidor no soporta se queda como estaba.
     */
    public DatabaseOptionsEntity withEdited(String characterSet, String collation, boolean isEncrypted, boolean isReadOnly, String comment, String owner) {
        return new DatabaseOptionsEntity(
            databaseName,
            isCharacterSetSupported,
            isCharacterSetSupported ? characterSet : this.characterSet,
            isCollationSupported,
            isCollationSupported ? collation : this.collation,
            isEncryptionSupported,
            isEncryptionSupported ? isEncrypted : this.isEncrypted,
            isReadOnlySupported,
            isReadOnlySupported ? isReadOnly : this.isReadOnly,
            isCommentSupported,
            isCommentSupported ? comment : this.comment,
            isOwnerSupported,
            isOwnerSupported ? owner : this.owner
        );
    }
}
