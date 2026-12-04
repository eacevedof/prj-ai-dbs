package modules.aichat.application.runaitool;

import java.sql.SQLException;

/**
 * Una herramienta que el modelo puede pedir: cada una tiene su servicio y RunAiToolService solo elige cual. Todas hablan
 * el mismo contrato de entrada y salida (RunAiToolDto y RunAiToolResultDto), el de la familia de herramientas.
 */
public interface AiToolService {

    /**
     * @throws SQLException un error de la BD que RunAiToolService devuelve al modelo como contenido
     */
    RunAiToolResultDto invoke(RunAiToolDto runAiToolDto) throws SQLException;
}
