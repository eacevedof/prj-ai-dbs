package modules.files.infrastructure.components;

import java.io.IOException;

/**
 * Una hoja de calculo que su libreria no sabe leer (danada, con contrasena, de otro formato con la extension cambiada):
 * POI y SODS lo dicen con excepciones propias no comprobadas; aqui pasa a ser un fichero ilegible mas, y la carga
 * sigue con los demas.
 */
public final class SpreadsheetReadException extends IOException {

    public SpreadsheetReadException(String message, Throwable cause) {
        super(message, cause);
    }
}
