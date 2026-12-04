package modules.aichat.infrastructure.controllers;

import java.io.IOException;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.domain.exceptions.InterfaceException;

import core.boot.ErrorLogComponent;
import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;

/**
 * Lo que comparten las ventanas de la IA: el repositorio de OpenAI no captura, asi que un fallo de red (IOException, o
 * la espera interrumpida) llega aqui, al controller, que es quien decide como enseñarlo.
 */
abstract class AbstractAiChatFxController extends AbstractFxController {

    @Override
    protected String getErrorMessage(Throwable throwable) {
        if (throwable instanceof IOException ioException) {
            return __(AiChatMessageEnum.CANNOT_CONNECT_X_X, getAiBaseUrl(), ioException.getMessage());
        }
        if (throwable instanceof InterruptedException) {
            return __(AiChatMessageEnum.CANNOT_CONNECT_X_X, getAiBaseUrl(), AiChatMessageEnum.DETAIL_INTERRUPTED);
        }
        return super.getErrorMessage(throwable);
    }

    /**
     * El texto del fallo para el usuario. Uno de infraestructura (que no es de negocio) ademas va a errors.log con su traza:
     * el usuario solo ve que algo ha fallado y quien mantiene la app, el detalle.
     */
    protected String getLoggedErrorMessage(Throwable throwable) {
        if (!(throwable instanceof InterfaceException)) {
            ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), throwable);
        }
        return getErrorMessage(throwable);
    }

    /**
     * La URL base con la que se enseña el fallo de red: la guardada, salvo que la ventana tenga otra en pantalla.
     */
    protected String getAiBaseUrl() {
        return GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of())).getBaseUrl();
    }
}
