package modules.shared.domain.exceptions;

/**
 * Un fallo de infraestructura (BD, red, disco) que un repositorio escala despues de dejar limpio lo suyo: hoy solo el
 * metodo transaccional, que hace ROLLBACK y lo relanza con el mensaje original. No es una excepcion controlada (no
 * implementa InterfaceException): llega al controller como fallo inesperado (5xx). Guarda la causa para que el
 * controller pueda enseñar el codigo SQL.
 */
public final class InfraException extends RuntimeException {

    private InfraException(Throwable cause) {
        super(cause.getMessage(), cause);
    }

    public static InfraException of(Throwable cause) {
        return new InfraException(cause);
    }
}
