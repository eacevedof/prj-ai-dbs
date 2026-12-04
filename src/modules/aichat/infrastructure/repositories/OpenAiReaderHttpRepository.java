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
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.json.JsonCoder;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * La API de OpenAI (o una compatible, como Ollama o LM Studio) por HTTP. Aqui van todas las peticiones de la IA y el
 * mapeo de sus errores; la API key no sale nunca en un mensaje. Es de lectura: no guarda nada, tampoco al pedir una
 * respuesta del chat (un POST que solo devuelve lo que contesta el modelo).
 */
public final class OpenAiReaderHttpRepository {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(AiChatConfigEnum.CONNECT_TIMEOUT_SECONDS))
        .build();

    private final JsonCoder jsonCoder;

    private OpenAiReaderHttpRepository() {
        this.jsonCoder = JsonCoder.getInstance();
    }

    public static OpenAiReaderHttpRepository getInstance() {
        return new OpenAiReaderHttpRepository();
    }

    /**
     * GET {base}/models: los ids de los modelos, ordenados alfabeticamente.
     * @throws AiChatException si la API responde con error (401, 429, otro) o con un cuerpo que no es JSON
     * @throws IOException si no hay red (sube sin traducir hasta el controller)
     */
    public List<String> getModelIds(String baseUrl, String apiKey) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + AiChatConfigEnum.MODELS_PATH))
            .timeout(Duration.ofSeconds(AiChatConfigEnum.REQUEST_TIMEOUT_SECONDS))
            .header(AiChatConfigEnum.HEADER_AUTHORIZATION, AiChatConfigEnum.BEARER_PREFIX + apiKey)
            .GET()
            .build();
        String body = getResponseBody(request, null);

        List<String> modelIds = new ArrayList<>();
        if (getDecodedBody(body).get(AiChatKeyEnum.DATA) instanceof List<?> models) {
            for (Object model : models) {
                if (model instanceof Map<?, ?> modelFields && modelFields.get(AiChatKeyEnum.ID) instanceof String modelId) modelIds.add(modelId);
            }
        }
        Collections.sort(modelIds);
        return modelIds;
    }

    /**
     * POST {base}/chat/completions: una vuelta de la conversacion. Devuelve la respuesta entera (choices, usage). No se
     * mandan temperature ni max_tokens: algunos modelos los rechazan.
     * @param messages los mensajes en formato OpenAI (el system incluido)
     * @param tools     las herramientas que puede pedir el modelo
     * @throws AiChatException si la API responde con error o la respuesta no trae opciones
     * @throws IOException si no hay red (sube sin traducir hasta el controller)
     */
    public Map<String, Object> getChatCompletion(
        String baseUrl, String apiKey, String model, List<Map<String, Object>> messages, List<Map<String, Object>> tools
    ) throws IOException, InterruptedException {
        String requestBody = jsonCoder.getEncodedObject(Primitives.of(
            AiChatKeyEnum.MODEL, model,
            AiChatKeyEnum.MESSAGES, messages,
            AiChatKeyEnum.TOOLS, tools,
            AiChatKeyEnum.TOOL_CHOICE, AiChatConfigEnum.TOOL_CHOICE_AUTO
        ));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + AiChatConfigEnum.CHAT_COMPLETIONS_PATH))
            .timeout(Duration.ofSeconds(AiChatConfigEnum.REQUEST_TIMEOUT_SECONDS))
            .header(AiChatConfigEnum.HEADER_AUTHORIZATION, AiChatConfigEnum.BEARER_PREFIX + apiKey)
            .header(AiChatConfigEnum.HEADER_CONTENT_TYPE, AiChatConfigEnum.CONTENT_TYPE_JSON)
            .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
            .build();
        Map<String, Object> chatCompletion = getDecodedBody(getResponseBody(request, model));
        if (!(chatCompletion.get(AiChatKeyEnum.CHOICES) instanceof List<?> choices) || choices.isEmpty()) {
            throw AiChatException.withCode(AiChatConfigEnum.CODE_BAD_RESPONSE, __(AiChatMessageEnum.INVALID_API_RESPONSE));
        }
        return chatCompletion;
    }

    /**
     * Envia la peticion y devuelve el cuerpo si es 200. Cualquier otro estado se traduce a AiChatException.
     * @param model el modelo de la peticion, o null si no hay (un 404 entonces es de la URL, no del modelo)
     */
    private String getResponseBody(HttpRequest request, String model) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        int status = response.statusCode();
        if (status == AiChatConfigEnum.HTTP_OK) return response.body();

        String message = getErrorMessage(response.body(), status);
        if (status == AiChatConfigEnum.HTTP_UNAUTHORIZED) throw AiChatException.withCode(status, __(AiChatMessageEnum.API_KEY_NOT_VALID));
        if (status == AiChatConfigEnum.HTTP_NOT_FOUND && model != null) throw AiChatException.withCode(status, __(AiChatMessageEnum.MODEL_NOT_FOUND_X, model));
        if (status == AiChatConfigEnum.HTTP_TOO_MANY_REQUESTS) throw AiChatException.withCode(status, __(AiChatMessageEnum.QUOTA_EXCEEDED_X, message));
        throw AiChatException.withCode(status, __(AiChatMessageEnum.API_ERROR_X_X, status, message));
    }

    /**
     * El cuerpo de error de OpenAI es {"error":{"message":"..."}}; si no se puede leer, el estado HTTP.
     */
    private String getErrorMessage(String body, int status) {
        if (jsonCoder.isObject(body)
            && getDecodedBody(body).get(AiChatKeyEnum.ERROR) instanceof Map<?, ?> error
            && error.get(AiChatKeyEnum.MESSAGE) instanceof String message) {
            return message;
        }
        return AiChatConfigEnum.HTTP_STATUS_PREFIX + status;
    }

    /**
     * @throws AiChatException si el cuerpo no es un objeto JSON (una pagina HTML de un proxy, por ejemplo)
     */
    private Map<String, Object> getDecodedBody(String body) {
        if (body == null) return Map.of();
        if (!jsonCoder.isObject(body)) {
            throw AiChatException.withCode(
                AiChatConfigEnum.CODE_BAD_RESPONSE,
                __(AiChatMessageEnum.API_ERROR_X_X, AiChatConfigEnum.CODE_BAD_RESPONSE, AiChatMessageEnum.DETAIL_INVALID_JSON_RESPONSE)
            );
        }
        return jsonCoder.getDecodedObject(body);
    }
}
