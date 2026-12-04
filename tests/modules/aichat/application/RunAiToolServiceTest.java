package modules.aichat.application;

import java.util.List;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.application.runaitool.RunAiToolDto;
import modules.aichat.application.runaitool.RunAiToolService;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * El servicio no captura: unos argumentos que no son un objeto JSON, una herramienta desconocida o una conexion no
 * permitida son errores de negocio que suben al controller.
 */
final class RunAiToolServiceTest extends AbstractTestCase {

    @Test
    void testArgumentsThatAreNotAJsonObjectRaiseABusinessError() {
        for (String argumentsJson : List.of("[]", "7", "")) {
            AiChatException aiChatException = assertThrows(AiChatException.class, () -> RunAiToolService.getInstance().invoke(getRunAiToolDto(
                AiToolEnum.RUN_SQL, argumentsJson, List.of()
            )));

            assertEquals(__(AiChatMessageEnum.INVALID_JSON_ARGUMENTS), aiChatException.getMessage());
        }
    }

    @Test
    void testAnUnknownToolRaisesABusinessError() {
        AiChatException aiChatException = assertThrows(AiChatException.class, () -> RunAiToolService.getInstance().invoke(getRunAiToolDto(
            "drop_everything", "{}", List.of()
        )));

        assertEquals(__(AiChatMessageEnum.UNKNOWN_TOOL_X, "drop_everything"), aiChatException.getMessage());
    }

    @Test
    void testAConnectionOutsideTheAllowedListIsRefusedBeforeTouchingTheSession() {
        AiChatException aiChatException = assertThrows(AiChatException.class, () -> RunAiToolService.getInstance().invoke(getRunAiToolDto(
            AiToolEnum.LIST_DATABASES, "{\"connection_id\":\"not-allowed\"}", List.of("other")
        )));

        assertEquals(__(AiChatMessageEnum.CONNECTION_NOT_ALLOWED_X, "not-allowed"), aiChatException.getMessage());
    }

    private RunAiToolDto getRunAiToolDto(String toolName, String argumentsJson, List<String> allowedConnectionUuids) {
        return RunAiToolDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CHAT_ID, "chat-1",
            AiChatKeyEnum.TOOL_NAME, toolName,
            AiChatKeyEnum.ARGUMENTS_JSON, argumentsJson,
            AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS, allowedConnectionUuids,
            AiChatKeyEnum.MAX_ROWS, 10
        ));
    }
}
