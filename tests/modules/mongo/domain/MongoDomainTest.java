package modules.mongo.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;
import modules.mongo.domain.services.MongoDangerousCommandDetector;
import modules.mongo.domain.services.MongoShellParser;

/**
 * La consola de MongoDB sin servidor: como se parte una orden tipo mongosh y que se considera peligroso.
 */
final class MongoDomainTest extends AbstractTestCase {

    private final MongoShellParser mongoShellParser = MongoShellParser.getInstance();
    private final MongoDangerousCommandDetector detector = MongoDangerousCommandDetector.getInstance();

    @Test
    void testCollectionMethodsWithArgumentsAndModifiers() {
        MongoShellCommandEntity find = mongoShellParser.getCommand("db.users.find({age: {$gt: 18}, name: \"a, b)\"}, {name: 1}).sort({age: -1}).limit(10);");
        MongoShellCommandEntity getCollection = mongoShellParser.getCommand("db.getCollection('my-coll').countDocuments()");
        MongoShellCommandEntity update = mongoShellParser.getCommand("db.users.updateMany({}, {$set: {tags: [1, 2]}})");

        assertEquals(MongoShellCommandTypeEnum.COLLECTION_METHOD, find.getType());
        assertEquals("users", find.getName());
        assertEquals("find", find.getMethod());
        assertEquals(List.of("{age: {$gt: 18}, name: \"a, b)\"}", "{name: 1}"), find.getArguments());
        assertEquals(List.of(List.of("sort", "{age: -1}"), List.of("limit", "10")), find.getModifiers());
        assertEquals("my-coll", getCollection.getName());
        assertEquals(List.of(), getCollection.getArguments());
        assertEquals(List.of("{}", "{$set: {tags: [1, 2]}}"), update.getArguments());
    }

    @Test
    void testShellCommandsAndRunCommand() {
        assertEquals(MongoShellCommandTypeEnum.SHOW_DATABASES, mongoShellParser.getCommand("show  dbs").getType());
        assertEquals(MongoShellCommandTypeEnum.SHOW_COLLECTIONS, mongoShellParser.getCommand("show collections;").getType());
        assertEquals("shop", mongoShellParser.getCommand("use shop").getName());
        assertEquals(List.of("{ping: 1}"), mongoShellParser.getCommand("db.runCommand({ping: 1})").getArguments());
        assertEquals(List.of("{buildInfo: 1}"), mongoShellParser.getCommand("{buildInfo: 1}").getArguments());
        assertEquals(MongoShellCommandTypeEnum.DROP_DATABASE, mongoShellParser.getCommand("db.dropDatabase()").getType());
        assertThrows(IllegalArgumentException.class, () -> mongoShellParser.getCommand("db.users.find({a: 1}"));
        assertThrows(IllegalArgumentException.class, () -> mongoShellParser.getCommand("select * from users"));
    }

    @Test
    void testDangerousCommands() {
        assertTrue(detector.isDangerous(mongoShellParser.getCommand("db.users.deleteMany({})")));
        assertTrue(detector.isDangerous(mongoShellParser.getCommand("db.users.drop()")));
        assertTrue(detector.isDangerous(mongoShellParser.getCommand("db.dropDatabase()")));
        assertTrue(detector.isDangerous(mongoShellParser.getCommand("{\"drop\": \"users\"}")));
        assertFalse(detector.isDangerous(mongoShellParser.getCommand("db.users.find({})")));
        assertFalse(detector.isDangerous(mongoShellParser.getCommand("db.users.insertOne({a: 1})")));
        assertFalse(detector.isDangerous(mongoShellParser.getCommand("{ping: 1}")));
    }
}
