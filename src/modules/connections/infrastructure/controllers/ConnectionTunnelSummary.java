package modules.connections.infrastructure.controllers;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;

/**
 * El resumen de por donde va la conexion, en la pestaña principal del dialogo (ConnectionDialogController), para no
 * olvidar que hay un tunel puesto en otra pestaña; en SQLite y Ficheros, que es la ruta.
 */
final class ConnectionTunnelSummary {

    String getText(String dbEngine, boolean isSshEnabled, boolean isHttpEnabled) {
        if (DbEngineEnum.FILES.equals(dbEngine)) {
            return __("Ficheros: cada .csv, .tsv, .json o .jsonl de la carpeta es una tabla, y también cada hoja de un .xlsx, .xls u .ods (si la ruta es un fichero, solo ese). Los cambios se escriben con «Guardar en ficheros».");
        }
        if (DbEngineEnum.SQLITE.equals(dbEngine)) {
            if (isHttpEnabled) return __("SQLite por el túnel HTTP: Fichero es la clave de la lista de BDs del PHP y Password, su YOG_SQLITE_PASSWORD.");
            if (isSshEnabled) return __("SQLite por SSH: Fichero es la ruta del .sqlite en el servidor; hace falta sqlite3 allí. Solo lectura.");
            return __("SQLite local: Fichero es la ruta del .sqlite. Si es una carpeta, al guardar se crea dentro un .sqlite vacío.");
        }
        if (isSshEnabled) return __("Va por el túnel SSH (pestaña SSH): Host y Puerto son la BD vista desde el servidor SSH.");
        if (isHttpEnabled) return __("Va por el túnel HTTP (pestaña HTTP): Host y Puerto son la BD vista desde el servidor del túnel.");
        return __("Conexión directa (sin túnel).");
    }
}
