package modules.aichat.application.getaiconnectiondefaults;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class GetAiConnectionDefaultsDto {

    private final String connectionUuid;

    private GetAiConnectionDefaultsDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(AiChatKeyEnum.CONNECTION_UUID));
    }

    public static GetAiConnectionDefaultsDto fromPrimitives(Map<String, Object> primitives) {
        return new GetAiConnectionDefaultsDto(primitives);
    }

    public String getConnectionUuid() {
        return connectionUuid;
    }
}
