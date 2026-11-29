package modules.redis.infrastructure.controllers;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.concurrent.Task;

/**
 * La cola de un hilo de una sesion de Redis de la pestaña (RedisTabController): una conexion de Jedis no admite dos
 * hilos a la vez (con un SCAN en pipeline a medias, otra peticion daba "Cannot use Jedis when in Pipeline"). El
 * resultado o el fallo vuelven al hilo de JavaFX.
 */
final class RedisSessionWorker {

    private static final int CLOSE_TIMEOUT_S = 10;

    private final ExecutorService sessionExecutor;

    RedisSessionWorker(String threadName) {
        this.sessionExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread daemonThread = new Thread(runnable, threadName);
            daemonThread.setDaemon(true);
            return daemonThread;
        });
    }

    <T> void run(Supplier<T> work, Consumer<T> onSucceeded, Consumer<Throwable> onFailed) {
        Task<T> backgroundTask = new Task<>() {
            @Override
            protected T call() {
                return work.get();
            }
        };
        backgroundTask.setOnSucceeded(event -> onSucceeded.accept(backgroundTask.getValue()));
        backgroundTask.setOnFailed(event -> onFailed.accept(backgroundTask.getException()));
        sessionExecutor.execute(backgroundTask);
    }

    /**
     * Descarta lo encolado; la tarea en curso sigue usando su Jedis (la E/S del socket no atiende la interrupcion).
     */
    void shutdownNow() {
        sessionExecutor.shutdownNow();
    }

    /**
     * Espera a que acabe la tarea en curso, con un tope por si se cuelga.
     */
    void awaitTermination() {
        try {
            sessionExecutor.awaitTermination(CLOSE_TIMEOUT_S, TimeUnit.SECONDS);
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
