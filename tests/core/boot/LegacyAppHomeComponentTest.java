package core.boot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import modules.shared.domain.enums.AppEnvKeyEnum;

import testcase.AbstractTestCase;

import core.config.Global;

/**
 * La app se llamaba JavaYog: ~/.javayog/javayog.sqlite pasa a ~/.aidbs/aidbs.sqlite sin perder nada. Con user.home
 * apuntando a target/: nunca toca la carpeta real del usuario.
 */
final class LegacyAppHomeComponentTest extends AbstractTestCase {

    @Test
    void testLegacyHomeAndSqliteAreRenamedOnce() throws IOException {
        Path userHome = Path.of("target", "test-home", "LegacyAppHomeComponentTest").toAbsolutePath();
        deleteTree(userHome);
        Path legacyHome = Files.createDirectories(userHome.resolve(".javayog"));
        Files.writeString(legacyHome.resolve("javayog.sqlite"), "db");
        Files.writeString(legacyHome.resolve("secret.key"), "key");
        String previousUserHome = System.getProperty("user.home");
        String previousAppHome = Global.getenv(AppEnvKeyEnum.AIDBS_HOME);
        System.setProperty("user.home", userHome.toString());
        Global.putenv(AppEnvKeyEnum.AIDBS_HOME, "");
        try {
            LegacyAppHomeComponent.getInstance().migrate();
            // una segunda vez no hace nada: la carpeta nueva ya existe
            LegacyAppHomeComponent.getInstance().migrate();
        }
        finally {
            System.setProperty("user.home", previousUserHome);
            Global.putenv(AppEnvKeyEnum.AIDBS_HOME, previousAppHome == null ? "" : previousAppHome);
        }

        assertTrue(Files.notExists(legacyHome));
        assertEquals("db", Files.readString(userHome.resolve(".aidbs").resolve("aidbs.sqlite")));
        assertEquals("key", Files.readString(userHome.resolve(".aidbs").resolve("secret.key")));
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.notExists(root)) return;
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }
}
