package modules.aichat.domain;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.DbEngineEnum;

import modules.aichat.domain.services.ReadOnlyCommandGuard;

/**
 * El clasificador de las ordenes de Redis y MongoDB del chat con IA: lista blanca, asi que lo desconocido es escritura.
 */
final class ReadOnlyCommandGuardTest extends AbstractTestCase {

    private final ReadOnlyCommandGuard redis = ReadOnlyCommandGuard.getInstance(DbEngineEnum.REDIS);
    private final ReadOnlyCommandGuard mongo = ReadOnlyCommandGuard.getInstance(DbEngineEnum.MONGODB);

    @Test
    void testRedisReadCommandsAreRead() {
        assertTrue(redis.isReadOnly("GET user:1"));
        assertTrue(redis.isReadOnly("get user:1"));
        assertTrue(redis.isReadOnly("SCAN 0 MATCH user:* COUNT 100"));
        assertTrue(redis.isReadOnly("HGETALL \"user 1\""));
        assertTrue(redis.isReadOnly("LRANGE queue 0 10"));
        assertTrue(redis.isReadOnly("INFO keyspace"));
        assertTrue(redis.isReadOnly("CONFIG GET maxmemory"));
        assertTrue(redis.isReadOnly("XPENDING stream group"));
    }

    @Test
    void testRedisWritesAndUnknownCommandsAreNotRead() {
        for (String command : new String[]{
            "SET a 1", "DEL a", "FLUSHALL", "FLUSHDB", "EXPIRE a 10", "CONFIG SET maxmemory 1", "EVAL \"return 1\" 0",
            "SORT list STORE dest", "ZRANGESTORE a b 0 1", "KEYS *", "MULTI", "SCRIPT FLUSH", "ACL SETUSER x on", "FUTURECOMMAND x"
        }) {
            assertFalse(redis.isReadOnly(command));
        }
    }

    @Test
    void testRedisCommandsThatLeakSecretsAreNotRead() {
        for (String command : new String[]{
            "CONFIG GET *", "CONFIG GET requirepass", "CONFIG GET masterauth", "CONFIG GET maxmemory requirepass",
            "CONFIG GET *pass*", "CONFIG GET", "ACL LIST", "ACL GETUSER default"
        }) {
            assertFalse(redis.isReadOnly(command));
        }
        assertTrue(redis.isReadOnly("config get MAXMEMORY"));
        assertTrue(redis.isReadOnly("CONFIG GET maxmemory databases"));
        assertTrue(redis.isReadOnly("CLIENT LIST"));
    }

    @Test
    void testAnUnparseableRedisLineRunsNothingSoItIsNotAWrite() {
        assertTrue(redis.isReadOnly("GET \"unterminated"));
    }

    @Test
    void testMongoReadsAreRead() {
        assertTrue(mongo.isReadOnly("show dbs"));
        assertTrue(mongo.isReadOnly("show collections"));
        assertTrue(mongo.isReadOnly("use shop"));
        assertTrue(mongo.isReadOnly("db.users.find({}).sort({a: 1}).limit(10)"));
        assertTrue(mongo.isReadOnly("db.users.countDocuments({age: {$gt: 3}})"));
        assertTrue(mongo.isReadOnly("db.users.aggregate([{$match: {a: 1}}, {$group: {_id: 1}}])"));
        assertTrue(mongo.isReadOnly("db.getCollection(\"users\").findOne({})"));
        assertTrue(mongo.isReadOnly("db.runCommand({ping: 1})"));
        assertTrue(mongo.isReadOnly("db.runCommand({listCollections: 1})"));
    }

    @Test
    void testMongoWritesAreNotRead() {
        for (String command : new String[]{
            "db.users.insertOne({a: 1})", "db.users.updateMany({}, {$set: {a: 1}})", "db.users.deleteMany({})", "db.users.drop()",
            "db.users.createIndex({a: 1})", "db.dropDatabase()", "db.runCommand({drop: \"users\"})", "db.runCommand({shutdown: 1})"
        }) {
            assertFalse(mongo.isReadOnly(command));
        }
    }

    @Test
    void testAMongoReadThatWritesOrRunsJavaScriptIsNotRead() {
        assertFalse(mongo.isReadOnly("db.users.aggregate([{$match: {a: 1}}, {$out: \"copy\"}])"));
        assertFalse(mongo.isReadOnly("db.users.aggregate([{$merge: {into: \"copy\"}}])"));
        assertFalse(mongo.isReadOnly("db.users.find({$where: \"sleep(1000)\"})"));
        assertFalse(mongo.isReadOnly("db.users.aggregate([{$addFields: {x: {$function: {body: \"function(){}\", args: [], lang: \"js\"}}}}])"));
    }

    @Test
    void testAJsonEscapeCannotHideAnEffectOperatorFromTheMongoGuard() {
        // Document.parse decodifica los escapes JSON de barra y u (u006f es la "o"): "$" + escape + "ut" llega a ser $out
        assertFalse(mongo.isReadOnly("db.users.aggregate([{$match: {a: 1}}, {\"$\\u006fut\": \"copy\"}])"));
        assertFalse(mongo.isReadOnly("db.users.aggregate([{\"\\u0024merge\": {into: \"copy\"}}])"));
        assertFalse(mongo.isReadOnly("db.users.find({\"$wh\\u0065re\": \"sleep(1000)\"})"));
        assertFalse(mongo.isReadOnly("db.users.find({}).sort({\"a\\u0062\": 1})"));
        assertFalse(mongo.isReadOnly("db.runCommand({\"p\\u0069ng\": 1})"));
    }

    @Test
    void testAnUnparseableMongoLineRunsNothingSoItIsNotAWrite() {
        assertTrue(mongo.isReadOnly("this is not mongo"));
    }

    @Test
    void testSqlEnginesAreNeverReadForACommandTool() {
        assertFalse(ReadOnlyCommandGuard.getInstance(DbEngineEnum.MYSQL).isReadOnly("SELECT 1"));
    }
}
