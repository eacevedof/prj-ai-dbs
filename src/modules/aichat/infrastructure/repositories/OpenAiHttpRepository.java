package modules.aichat.infrastructure.repositories;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.bson.Document;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * La API de OpenAI (o una compatible, como Ollama o LM Studio) por HTTP. Aqui van todas las peticiones de la IA y el
 * mapeo de sus errores; la API key no sale nunca en un mensaje.
 */
public final class OpenAiHttpRepository {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(AiChatConfigEnum.CONNECT_TIMEOUT_SECONDS))
        .build();

    private static final int HTTP_OK = 200;
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int HTTP_NOT_FOUND = 404;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final int CODE_NO_CONNECTION = 503;

    private OpenAiHttpRepository() {
    }

    public static OpenAiHttpRepository getInstance() {
        return new OpenAiHttpRepository();
    }

    /**
     * GET {base}/models: los ids de los modelos, ordenados alfabeticamente.
     * @throws AiChatException si la API no responde bien (401, 429, otro, o sin red)
     */
    public List<String> getModelIds(String baseUrl, String apiKey) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/models"))
            .timeout(Duration.ofSeconds(AiChatConfigEnum.REQUEST_TIMEOUT_SECONDS))
            .header("Authorization", "Bearer " + apiKey)
            .GET()
            .build();
        String body = send(baseUrl, request, null);

        List<String> modelIds = new ArrayList<>();
        for (Document model : parseBody(body).getList("data", Document.class, Collections.emptyList())) {
            String modelId = model.getString("id");
            if (modelId != null) modelIds.add(modelId);
        }
        Collections.sort(modelIds);
        return modelIds;
    }

    /**
     * Envia la peticion y devuelve el cuerpo si es 200. Cualquier otro estado se traduce a AiChatException.
     * @param model el modelo de la peticion, o null si no hay (un 404 entonces es de la URL, no del modelo)
     */
    private String send(String baseUrl, HttpRequest request, String model) {
        HttpResponse<String> response;
        try {
            response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        catch (IOException e) {
            throw AiChatException.withCode(CODE_NO_CONNECTION, __(AiChatMessageEnum.CANNOT_CONNECT_X_X, baseUrl, e.getMessage()));
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw AiChatException.withCode(CODE_NO_CONNECTION, __(AiChatMessageEnum.CANNOT_CONNECT_X_X, baseUrl, "interrupted"));
        }

        int status = response.statusCode();
        if (status == HTTP_OK) return response.body();

        String message = getErrorMessage(response.body(), status);
        if (status == HTTP_UNAUTHORIZED) throw AiChatException.withCode(status, __(AiChatMessageEnum.API_KEY_NOT_VALID));
        if (status == HTTP_NOT_FOUND && model != null) throw AiChatException.withCode(status, __(AiChatMessageEnum.MODEL_NOT_FOUND_X, model));
        if (status == HTTP_TOO_MANY_REQUESTS) throw AiChatException.withCode(status, __(AiChatMessageEnum.QUOTA_EXCEEDED_X, message));
        throw AiChatException.withCode(status, __(AiChatMessageEnum.API_ERROR_X_X, status, message));
    }

    /**
     * El cuerpo de error de OpenAI es {"error":{"message":"..."}}; si no se puede leer, el estado HTTP.
     */
    private String getErrorMessage(String body, int status) {
        try {
            Document error = parseBody(body).get("error", Document.class);
            if (error != null && error.getString("message") != null) return error.getString("message");
        }
        catch (AiChatException e) {
            // cuerpo que no es JSON: se usa el estado
        }
        return "HTTP " + status;
    }

    private Document parseBody(String body) {
        try {
            return Document.parse(body == null ? "{}" : body);
        }
        catch (RuntimeException e) {
            throw AiChatException.withCode(502, __(AiChatMessageEnum.API_ERROR_X_X, 502, "invalid JSON response"));
        }
    }
}
