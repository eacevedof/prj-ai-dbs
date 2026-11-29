package core.boot;

import java.nio.file.Path;

import modules.shared.domain.enums.AppEnvKeyEnum;

import core.config.Global;

/**
 * Rutas de la app. Los datos del usuario (BD local, logs) viven fuera del repo, en ~/.aidbs, salvo que
 * AIDBS_HOME diga otra cosa (los tests la apuntan a storage/). Con "/" tambien en Windows.
 */
public final class BootPathsEnum {

    public static final String PATH_MIGRATIONS = "modules/devops/infrastructure/migrations";

    private BootPathsEnum() {
    }

    public static String getPathAppHome() {
        String appHome = Global.getenv(AppEnvKeyEnum.AIDBS_HOME);
        if (appHome != null && !appHome.isBlank()) {
            return appHome.trim().replace("\\", "/");
        }
        return getPathDefaultAppHome();
    }

    /**
     * La carpeta sin AIDBS_HOME: ~/.aidbs (hasta 0.76.0, ~/.javayog; la mueve LegacyAppHomeComponent).
     */
    public static String getPathDefaultAppHome() {
        return Path.of(System.getProperty("user.home"), ".aidbs").toString().replace("\\", "/");
    }

    /**
     * Motor "Ficheros": el SQLite de trabajo de una conexion, con sus CSV y JSON cargados como tablas.
     */
    public static String getPathFilesWorkingDb(String connectionUuid) {
        return getPathAppHome() + "/files-engine/" + connectionUuid + ".sqlite";
    }

    public static String getPathSqlite() {
        return getPathAppHome() + "/aidbs.sqlite";
    }
}
