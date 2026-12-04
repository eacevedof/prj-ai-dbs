package modules.query.domain;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.query.domain.services.DestructiveSqlDetector;

/**
 * Lo que pide confirmacion en una conexion de produccion (feature 44).
 */
final class DestructiveSqlDetectorTest extends AbstractTestCase {

    private final DestructiveSqlDetector destructiveSqlDetector = DestructiveSqlDetector.getInstance();

    @Test
    void testUpdateAndDeleteWithoutWhereAreDestructive() {
        assertTrue(destructiveSqlDetector.isDestructive("UPDATE users SET active = 0"));
        assertTrue(destructiveSqlDetector.isDestructive("delete from users"));
        assertTrue(destructiveSqlDetector.isDestructive("-- limpiar\nDELETE FROM users"));
    }

    @Test
    void testUpdateAndDeleteWithWhereAreNot() {
        assertFalse(destructiveSqlDetector.isDestructive("UPDATE users SET active = 0 WHERE id = 3"));
        assertFalse(destructiveSqlDetector.isDestructive("DELETE FROM users\nwhere id IN (1, 2)"));
    }

    @Test
    void testWhereInsideLiteralsOrCommentsDoesNotCount() {
        assertTrue(destructiveSqlDetector.isDestructive("UPDATE users SET note = 'where am i'"));
        assertTrue(destructiveSqlDetector.isDestructive("UPDATE `where` SET a = 1"));
        assertTrue(destructiveSqlDetector.isDestructive("DELETE FROM users -- WHERE id = 1"));
        assertFalse(destructiveSqlDetector.isDestructive("UPDATE t SET a = '-- x' WHERE id = 1"));
    }

    @Test
    void testDropAndTruncateAreDestructive() {
        assertTrue(destructiveSqlDetector.isDestructive("DROP TABLE users"));
        assertTrue(destructiveSqlDetector.isDestructive("drop database shop"));
        assertTrue(destructiveSqlDetector.isDestructive("TRUNCATE users"));
    }

    @Test
    void testWithPrefixBeforeUpdateOrDeleteIsLookedThrough() {
        assertTrue(destructiveSqlDetector.isDestructive("WITH x AS (SELECT id FROM t) DELETE FROM t"));
        assertTrue(destructiveSqlDetector.isDestructive("WITH RECURSIVE a AS (SELECT 1), b (n) AS (SELECT n FROM a) UPDATE t SET v = 0"));
        assertFalse(destructiveSqlDetector.isDestructive("WITH x AS (SELECT id FROM t) DELETE FROM t WHERE id IN (SELECT id FROM x)"));
        assertFalse(destructiveSqlDetector.isDestructive("WITH x AS (SELECT id FROM t) SELECT * FROM x"));
    }

    @Test
    void testOnlyTheWhereOutsideParenthesesCounts() {
        assertTrue(destructiveSqlDetector.isDestructive("UPDATE t SET a = (SELECT b FROM u WHERE u.id = 1)"));
        assertTrue(destructiveSqlDetector.isDestructive("DELETE FROM t USING (SELECT id FROM u WHERE u.x = 1) s"));
        assertFalse(destructiveSqlDetector.isDestructive("UPDATE t SET a = (SELECT b FROM u WHERE u.id = 1) WHERE t.id = 2"));
    }

    @Test
    void testAlterTableDropIsDestructive() {
        assertTrue(destructiveSqlDetector.isDestructive("ALTER TABLE users DROP COLUMN note"));
        assertTrue(destructiveSqlDetector.isDestructive("alter table users drop constraint fk_user"));
        assertFalse(destructiveSqlDetector.isDestructive("ALTER TABLE users ADD COLUMN note TEXT"));
        assertFalse(destructiveSqlDetector.isDestructive("ALTER TABLE users ADD COLUMN note TEXT DEFAULT 'drop'"));
    }

    @Test
    void testHashIsAlwaysACommentBecauseTheEngineIsUnknown() {
        assertTrue(destructiveSqlDetector.isDestructive("DELETE FROM t # WHERE id = 1"));
    }

    @Test
    void testReadsAndInsertsAreNot() {
        assertFalse(destructiveSqlDetector.isDestructive("SELECT * FROM users"));
        assertFalse(destructiveSqlDetector.isDestructive("INSERT INTO users (id) VALUES (1)"));
        assertFalse(destructiveSqlDetector.isDestructive("SELECT 'DROP TABLE x'"));
    }
}
