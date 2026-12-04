package modules.explorer.domain;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;

/**
 * Las opciones de una BD al llegar en un DTO: los nombres se recortan; el comentario no, para compararlo con el original tal cual.
 */
final class DatabaseOptionsEntityTest extends AbstractTestCase {

    @Test
    void testNamesAreTrimmedButTheCommentIsKeptAsIs() {
        DatabaseOptionsEntity databaseOptionsEntity = DatabaseOptionsEntity.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.DB_NAME, " db_shop ",
            ExplorerKeyEnum.CHARACTER_SET, " utf8mb4 ",
            ExplorerKeyEnum.COLLATION, " utf8mb4_bin ",
            ExplorerKeyEnum.OWNER, " root ",
            ExplorerKeyEnum.COMMENT, " the shop "
        ));

        assertEquals("db_shop", databaseOptionsEntity.databaseName());
        assertEquals("utf8mb4", databaseOptionsEntity.characterSet());
        assertEquals("utf8mb4_bin", databaseOptionsEntity.collation());
        assertEquals("root", databaseOptionsEntity.owner());
        assertEquals(" the shop ", databaseOptionsEntity.comment());
    }
}
