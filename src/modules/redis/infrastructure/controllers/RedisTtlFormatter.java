package modules.redis.infrastructure.controllers;

import java.util.concurrent.TimeUnit;

import static core.config.Global.__;

/**
 * La caducidad de una clave de Redis como se lee en la pestaña: "sin caducidad", "caduca en 90 s", "en 5 min"...
 */
final class RedisTtlFormatter {

    String getTtlText(long ttlMs) {
        if (ttlMs < 0) return __("sin caducidad");
        long seconds = TimeUnit.MILLISECONDS.toSeconds(ttlMs);
        if (seconds < 120) return __("caduca en {0} s", seconds);
        if (seconds < 7200) return __("caduca en {0} min", seconds / 60);
        return __("caduca en {0} h", seconds / 3600);
    }
}
