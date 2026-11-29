package core.boot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * La app se llamo JavaYog hasta la 0.76.0: sus datos vivian en ~/.javayog/javayog.sqlite. Al arrancar, antes de las
 * migraciones, la carpeta antigua pasa a ser la nueva (~/.aidbs) y la BD local se renombra a aidbs.sqlite, para no
 * perder conexiones, historial ni secret.key. Si ya existe la carpeta nueva no se toca la antigua.
 */
public final class LegacyAppHomeComponent {

    private static final String LEGACY_HOME_DIR = ".javayog";
    private static final String LEGACY_SQLITE_FILE = "javayog.sqlite";

    private LegacyAppHomeComponent() {
    }

    public static LegacyAppHomeComponent getInstance() {
        return new LegacyAppHomeComponent();
    }

    /**
     * @throws UncheckedIOException si no se puede mover: abrir con la carpeta vacia escondería las conexiones guardadas
     */
    public void migrate() {
        Path appHome = Path.of(BootPathsEnum.getPathAppHome());
        Path legacyHome = Path.of(System.getProperty("user.home"), LEGACY_HOME_DIR);
        try {
            if (!Files.exists(appHome) && Files.isDirectory(legacyHome) && appHome.equals(Path.of(BootPathsEnum.getPathDefaultAppHome()))) {
                Files.move(legacyHome, appHome);
            }
            Path legacySqlite = appHome.resolve(LEGACY_SQLITE_FILE);
            Path sqlite = Path.of(BootPathsEnum.getPathSqlite());
            if (!Files.exists(sqlite) && Files.isRegularFile(legacySqlite)) {
                Files.move(legacySqlite, sqlite);
            }
        }
        catch (IOException e) {
            throw new UncheckedIOException("Cannot move " + legacyHome + " to " + appHome + ": close any running JavaYog and retry", e);
        }
    }
}
