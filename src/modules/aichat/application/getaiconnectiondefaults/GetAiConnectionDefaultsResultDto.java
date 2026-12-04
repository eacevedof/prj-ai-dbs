package modules.aichat.application.getaiconnectiondefaults;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class GetAiConnectionDefaultsResultDto {

    private final String connectionName;
    private final String dbEngine;
    private final boolean isProduction;
    private final boolean isSelected;
    private final boolean isAiWrite;

    private GetAiConnectionDefaultsResultDto(Map<String, Object> primitives) {
        this.connectionName = getTrimmedString(primitives.get(AiChatKeyEnum.CONNECTION_NAME));
        this.dbEngine = getTrimmedString(primitives.get(AiChatKeyEnum.DB_ENGINE));
        this.isProduction = getBool(primitives.get(AiChatKeyEnum.IS_PRODUCTION));
        this.isSelected = getBool(primitives.get(AiChatKeyEnum.IS_SELECTED));
        this.isAiWrite = getBool(primitives.get(AiChatKeyEnum.IS_AI_WRITE));
    }

    public static GetAiConnectionDefaultsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetAiConnectionDefaultsResultDto(primitives);
    }

    public String getConnectionName() {
        return connectionName;
    }

    public String getDbEngine() {
        return dbEngine;
    }

    public boolean isProduction() {
        return isProduction;
    }

    /**
     * Si la conexion sale marcada en la lista (la IA la puede consultar en el siguiente envio).
     */
    public boolean isSelected() {
        return isSelected;
    }

    /**
     * Si el check "Escritura IA" sale marcado (la IA escribe sin preguntar).
     */
    public boolean isAiWrite() {
        return isAiWrite;
    }
}
