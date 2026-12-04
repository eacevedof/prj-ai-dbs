package modules.aichat.domain.services;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import modules.connections.domain.enums.DbEngineEnum;

import modules.redis.domain.services.RedisCommandLineParser;

import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.enums.MongoShellMethodEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;
import modules.mongo.domain.services.MongoShellParser;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * El hermano de {@link ReadOnlySqlGuard} para Redis y MongoDB: dice si una orden es <b>seguro</b> lectura. Aqui es una
 * lista blanca (solo lo conocido pasa como lectura), porque ninguno de los dos motores tiene sesion de solo lectura. Lo
 * que no es lectura va al permiso de escritura de RunAiCommandService. Una orden que el parser no entiende devuelve true:
 * no se ejecuta nada, el servicio de la consola contesta con su error. Dominio puro: no toca la BD.
 */
public final class ReadOnlyCommandGuard {

    private static final Set<String> REDIS_READ_COMMANDS = Set.of(
        "GET", "MGET", "STRLEN", "GETRANGE", "SUBSTR", "EXISTS", "TYPE", "TTL", "PTTL", "EXPIRETIME", "PEXPIRETIME", "DBSIZE",
        "SCAN", "SSCAN", "HSCAN", "ZSCAN", "HGET", "HMGET", "HGETALL", "HKEYS", "HVALS", "HLEN", "HEXISTS", "HSTRLEN",
        "HRANDFIELD", "LRANGE", "LLEN", "LINDEX", "LPOS", "SMEMBERS", "SCARD", "SISMEMBER", "SMISMEMBER", "SRANDMEMBER",
        "SINTER", "SINTERCARD", "SUNION", "SDIFF", "ZRANGE", "ZRANGEBYSCORE", "ZRANGEBYLEX", "ZREVRANGE", "ZREVRANGEBYSCORE",
        "ZREVRANGEBYLEX", "ZCARD", "ZSCORE", "ZMSCORE", "ZRANK", "ZREVRANK", "ZCOUNT", "ZLEXCOUNT", "ZRANDMEMBER", "XLEN",
        "XRANGE", "XREVRANGE", "BITCOUNT", "BITPOS", "GETBIT", "GEOPOS", "GEODIST", "GEOHASH", "GEOSEARCH", "INFO", "PING",
        "ECHO", "TIME", "XPENDING", "LASTSAVE", "RANDOMKEY", "STRALGO", "LCS"
    );
    // comando + subcomando
    private static final Set<String> REDIS_READ_SUBCOMMANDS = Set.of(
        "CLIENT LIST", "CLIENT INFO", "CLIENT GETNAME", "SLOWLOG GET", "SLOWLOG LEN", "COMMAND COUNT",
        "COMMAND INFO", "COMMAND DOCS", "MEMORY USAGE", "MEMORY STATS", "OBJECT ENCODING", "OBJECT FREQ", "OBJECT IDLETIME",
        "OBJECT REFCOUNT", "XINFO STREAM", "XINFO GROUPS", "XINFO CONSUMERS", "PUBSUB CHANNELS", "PUBSUB NUMSUB",
        "ACL WHOAMI", "ACL USERS", "MODULE LIST"
    );
    // CONFIG GET solo con estos ajustes (todos los parametros): requirepass, masterauth, masteruser, tls-key-file-pass o un
    // patron como * los devolverian en claro y saldrian hacia el modelo
    private static final String REDIS_CONFIG_GET = "CONFIG GET";
    private static final Set<String> REDIS_CONFIG_GET_SAFE_PARAMETERS = Set.of(
        "maxmemory", "maxmemory-policy", "maxclients", "databases", "appendonly", "appendfsync", "save", "timeout",
        "tcp-keepalive", "hz", "loglevel", "dbfilename", "port", "slowlog-log-slower-than", "slowlog-max-len"
    );
    private static final Set<String> MONGO_READ_METHODS = Set.of(
        MongoShellMethodEnum.FIND, MongoShellMethodEnum.FIND_ONE, MongoShellMethodEnum.COUNT_DOCUMENTS,
        MongoShellMethodEnum.ESTIMATED_DOCUMENT_COUNT, MongoShellMethodEnum.DISTINCT, MongoShellMethodEnum.AGGREGATE,
        MongoShellMethodEnum.GET_INDEXES
    );
    private static final Set<String> MONGO_READ_RUN_COMMANDS = Set.of(
        "ping", "hello", "ismaster", "buildinfo", "listcollections", "listdatabases", "listindexes", "dbstats", "collstats",
        "count", "distinct", "find", "serverstatus"
    );
    private static final Pattern MONGO_FIRST_KEY_PATTERN = Pattern.compile("^\\s*\\{\\s*[\"']?([A-Za-z_$][\\w$]*)[\"']?\\s*:");
    // lo que escribe o ejecuta JavaScript aunque se cuele en una lectura: $out y $merge escriben; $function, $accumulator y $where ejecutan JS
    private static final Pattern MONGO_EFFECT_PATTERN = Pattern.compile("[\"']?\\$(?:out|merge|function|accumulator|where)\\b",Pattern.CASE_INSENSITIVE);

    private final String dbEngine;

    private ReadOnlyCommandGuard(String dbEngine) {
        this.dbEngine = dbEngine;
    }

    public static ReadOnlyCommandGuard getInstance(String dbEngine) {
        return new ReadOnlyCommandGuard(dbEngine);
    }

    /**
     * true solo si es seguro que la orden no escribe; ante la duda, false (escritura).
     */
    public boolean isReadOnly(String command) {
        return switch (dbEngine) {
            case DbEngineEnum.REDIS -> isRedisReadOnly(command);
            case DbEngineEnum.MONGODB -> isMongoReadOnly(command);
            default -> false;
        };
    }

    private boolean isRedisReadOnly(String commandLine) {
        List<String> arguments;
        try {
            arguments = RedisCommandLineParser.getInstance().getArguments(commandLine);
        }
        catch (IllegalArgumentException e) {
            return true;
        }
        if (arguments.isEmpty()) return true;
        String command = arguments.getFirst().toUpperCase(Locale.ROOT);
        if (REDIS_READ_COMMANDS.contains(command)) return true;
        if (arguments.size() < 2) return false;
        String commandAndSubcommand = command + " " + arguments.get(1).toUpperCase(Locale.ROOT);
        if (commandAndSubcommand.equals(REDIS_CONFIG_GET)) return isRedisConfigGetSafe(arguments.subList(2, arguments.size()));
        return REDIS_READ_SUBCOMMANDS.contains(commandAndSubcommand);
    }

    private boolean isRedisConfigGetSafe(List<String> parameters) {
        return !parameters.isEmpty() && parameters.stream()
            .allMatch(parameter -> REDIS_CONFIG_GET_SAFE_PARAMETERS.contains(parameter.toLowerCase(Locale.ROOT)));
    }

    private boolean isMongoReadOnly(String commandLine) {
        MongoShellCommandEntity command;
        try {
            command = MongoShellParser.getInstance().getCommand(commandLine);
        }
        catch (IllegalArgumentException e) {
            return true;
        }
        if (hasEffectOperator(command)) return false;
        return switch (command.getType()) {
            case MongoShellCommandTypeEnum.SHOW_DATABASES, MongoShellCommandTypeEnum.SHOW_COLLECTIONS, MongoShellCommandTypeEnum.USE -> true;
            case MongoShellCommandTypeEnum.COLLECTION_METHOD -> MONGO_READ_METHODS.contains(command.getMethod());
            case MongoShellCommandTypeEnum.RUN_COMMAND -> {
                var firstKeyMatcher = MONGO_FIRST_KEY_PATTERN.matcher(command.getArguments().isEmpty() ? "" : command.getArguments().getFirst());
                yield firstKeyMatcher.find() && MONGO_READ_RUN_COMMANDS.contains(firstKeyMatcher.group(1).toLowerCase(Locale.ROOT));
            }
            default -> false;
        };
    }

    /**
     * Un escape (como out, que Document.parse decodifica a $out) puede esconder un operador: cuenta como efecto.
     */
    private boolean hasEffectOperator(MongoShellCommandEntity command) {
        if (command.getArguments().stream().anyMatch(this::isEffectPart)) return true;
        return command.getModifiers().stream().flatMap(List::stream).anyMatch(this::isEffectPart);
    }

    private boolean isEffectPart(String part) {
        return part.contains(AiChatConfigEnum.ESCAPE_CHAR) || MONGO_EFFECT_PATTERN.matcher(part).find();
    }
}
