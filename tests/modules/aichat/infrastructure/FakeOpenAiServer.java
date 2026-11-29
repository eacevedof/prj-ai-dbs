package modules.aichat.infrastructure;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import com.sun.net.httpserver.HttpServer;

/**
 * Un servidor HTTP falso que hace de API de OpenAI: las respuestas se encolan y cada peticion recibida se registra.
 * Escucha en 127.0.0.1 y en un puerto libre.
 */
public final class FakeOpenAiServer implements AutoCloseable {

    public record Reply(int status, String body) {
    }

    public record Request(String method, String path, String authorization, String body) {
    }

    private final HttpServer server;
    private final ConcurrentLinkedDeque<Reply> replies = new ConcurrentLinkedDeque<>();
    private final List<Request> requests = Collections.synchronizedList(new ArrayList<>());

    public FakeOpenAiServer() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Request(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                requestBody
            ));
            Reply reply = replies.pollFirst();
            if (reply == null) reply = new Reply(500, "{\"error\":{\"message\":\"no reply queued\"}}");

            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(reply.status(), bytes.length);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(bytes);
            }
        });
        server.start();
    }

    public void enqueue(int status, String jsonBody) {
        replies.addLast(new Reply(status, jsonBody));
    }

    /**
     * La URL base que se configuraria en la app: http://127.0.0.1:puerto/v1.
     */
    public String getBaseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public List<Request> getRequests() {
        return List.copyOf(requests);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
