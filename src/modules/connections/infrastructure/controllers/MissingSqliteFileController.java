package modules.connections.infrastructure.controllers;

import java.io.IOException;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.connections.application.createsqlitefile.CreateSqliteFileDto;
import modules.connections.application.createsqlitefile.CreateSqliteFileService;
import modules.connections.domain.exceptions.SqliteFileNotFoundException;

/**
 * El SQLite local cuyo fichero no existe (al conectar, probar, guardar o elegirlo de destino de una copia): pregunta si
 * se crea vacio y, si se acepta, lo crea (es local e instantaneo: va en el hilo de JavaFX). Quien llama repite lo que
 * fallo si devuelve true.
 */
public final class MissingSqliteFileController extends AbstractFxController {

    private MissingSqliteFileController() {
    }

    public static MissingSqliteFileController getInstance() {
        return new MissingSqliteFileController();
    }

    /**
     * true si el error era un fichero SQLite que no existe y ya se ha creado; false si era otro error, se dijo que no o
     * no se pudo crear (ese fallo ya se ha enseñado).
     */
    public boolean isFileCreated(Throwable throwable) {
        if (!(throwable instanceof SqliteFileNotFoundException sqliteFileNotFoundException)) return false;
        String sqlitePath = sqliteFileNotFoundException.getSqlitePath();
        if (!isConfirmed(__("No existe el fichero SQLite {0}. ¿Crearlo vacío y seguir?", sqlitePath))) return false;
        try {
            CreateSqliteFileService.getInstance().invoke(CreateSqliteFileDto.fromPrimitives(Primitives.of("sqlitePath", sqlitePath)));
            return true;
        }
        catch (IOException | RuntimeException e) {
            showError(e);
            return false;
        }
    }
}
