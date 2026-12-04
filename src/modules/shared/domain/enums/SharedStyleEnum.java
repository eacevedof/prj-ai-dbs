package modules.shared.domain.enums;

/**
 * Las clases CSS que comparten varios modulos (styles.css y dark.css).
 */
public final class SharedStyleEnum {

    // todo aviso de produccion: cabecera en rojo
    public static final String PRODUCTION_ALERT = "production-alert";
    // la marca PROD junto al nombre de una conexion de produccion
    public static final String PRODUCTION_BADGE = "production-badge";
    // el motor de una conexion en una lista
    public static final String ENGINE_BADGE = "engine-badge";
    // texto de resultado en monoespaciado
    public static final String RESULT_TEXT = "result-text";
    // linea pequena de estado
    public static final String QUERY_STATUS = "query-status";
    // con QUERY_STATUS: el texto en rojo de un fallo (rojo claro en el tema oscuro)
    public static final String FORM_MESSAGE_ERROR = "form-message-error";

    private SharedStyleEnum() {
    }
}
