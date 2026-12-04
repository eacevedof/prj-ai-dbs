package modules.aichat.domain.enums;

import java.util.Map;

import modules.connections.domain.enums.DbEngineEnum;

/**
 * Las sentencias que fijan el modo de la sesion SQL del chat con IA, por motor. SQL Server no tiene equivalente por
 * sesion: ahi solo queda el guard.
 */
public final class AiSessionModeEnum {

    public static final Map<String, String> READ_ONLY_STATEMENT_BY_ENGINE = Map.of(
        DbEngineEnum.MYSQL, "SET SESSION TRANSACTION READ ONLY",
        DbEngineEnum.PGSQL, "SET SESSION CHARACTERISTICS AS TRANSACTION READ ONLY",
        DbEngineEnum.SQLITE, "PRAGMA query_only = ON"
    );
    public static final Map<String, String> READ_WRITE_STATEMENT_BY_ENGINE = Map.of(
        DbEngineEnum.MYSQL, "SET SESSION TRANSACTION READ WRITE",
        DbEngineEnum.PGSQL, "SET SESSION CHARACTERISTICS AS TRANSACTION READ WRITE",
        DbEngineEnum.SQLITE, "PRAGMA query_only = OFF"
    );

    private AiSessionModeEnum() {
    }
}
