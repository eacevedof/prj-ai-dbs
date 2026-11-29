package modules.connections.infrastructure.components.httptunnel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import org.xml.sax.SAXException;

import modules.shared.domain.Primitives;

/**
 * Cliente del tunel HTTP de SQLyog (protocolo "SQLyog Tunnel 13.21"), el que sirve el PHP de prj-yog: cada sentencia
 * es un POST con un XML (host, usuario, password, BD, charset, puerto y query, todo en base64) y la respuesta es otro
 * XML con un &lt;result&gt; por sentencia o result set. El tunel no guarda sesion: cada peticion abre su propia conexion
 * al MySQL, por eso la BD va en cada una.
 * No conoce las conexiones guardadas: recibe un HttpTunnelTarget (lo monta ConnectionAdapterFactory).
 */
public final class HttpTunnelClientComponent {

    public static final String TUNNEL_VERSION = "13.21";
    private static final String CHARSET = "utf8mb4";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_ERROR_BODY_CHARS = 200;
    // el principio de la respuesta al ping de SQLyog (?app)
    private static final String TUNNEL_VERSION_PREFIX = "TunnelVersion:";

    private final String userAgent;
    private final URI tunnelUri;
    private final Duration requestTimeout;
    private final String host;
    private final int port;
    private final String userName;
    private final String userPassword;
    private final HttpClient httpClient;
    private final AtomicReference<CompletableFuture<?>> runningRequest = new AtomicReference<>();
    private final HttpTunnelMessageFormatter httpTunnelMessageFormatter;

    /**
     * La URL base del tunel (la guardada) y el motor (HttpTunnelUrlBuilder.ENGINE_*: elige el segmento de la URL),
     * el tiempo maximo de cada peticion, el servidor de BD visto desde el tunel con sus credenciales y el User-Agent
     * con el que se presenta la app.
     */
    public record HttpTunnelTarget(
        String httpUrl,
        String engine,
        int timeoutS,
        String host,
        int port,
        String userName,
        String userPassword,
        String userAgent
    ) {
    }

    private HttpTunnelClientComponent(HttpTunnelTarget httpTunnelTarget) {
        this.userAgent = httpTunnelTarget.userAgent();
        this.tunnelUri = URI.create(HttpTunnelUrlBuilder.getInstance().getEngineUrl(httpTunnelTarget.httpUrl(), httpTunnelTarget.engine()));
        this.requestTimeout = Duration.ofSeconds(httpTunnelTarget.timeoutS());
        this.host = httpTunnelTarget.host();
        this.port = httpTunnelTarget.port();
        this.userName = httpTunnelTarget.userName();
        this.userPassword = httpTunnelTarget.userPassword();
        this.httpTunnelMessageFormatter = HttpTunnelMessageFormatter.getInstance();
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    }

    public static HttpTunnelClientComponent getInstance(HttpTunnelTarget httpTunnelTarget) {
        return new HttpTunnelClientComponent(httpTunnelTarget);
    }

    /**
     * El ping de SQLyog (?app): el tunel contesta "TunnelVersion:13.21". Sirve para saber que la URL y el token valen
     * antes de tocar la BD.
     * @throws SQLException si no contesta, contesta otra cosa o falta una extension PHP
     */
    public String getTunnelVersion() throws SQLException {
        String separator = tunnelUri.getRawQuery() == null ? "?" : "&";
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(tunnelUri + separator + HttpTunnelUrlBuilder.PING_PARAMETER))
            .timeout(requestTimeout)
            .header("User-Agent", userAgent)
            .GET()
            .build();
        String body = new String(send(httpRequest), StandardCharsets.UTF_8).trim();
        if (!body.startsWith(TUNNEL_VERSION_PREFIX)) throw new SQLException(getUnexpectedBodyMessage(body));
        String version = body.substring(TUNNEL_VERSION_PREFIX.length());
        if (version.contains("PHP_MODULE_NOT_INSTALLED")) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.PHP_EXTENSION_MISSING));
        return version;
    }

    /**
     * Ejecuta el SQL en la BD dada (vacia = ninguna). isBatch: varias sentencias separadas por ";" que el tunel
     * ejecuta en orden en la misma conexion, devolviendo solo el resultado de la ultima; si una falla, para ahi
     * (y lo no confirmado se deshace al cerrar su conexion).
     * @throws SQLException con el numero y el mensaje del MySQL si la sentencia falla
     */
    public List<HttpTunnelResult> execute(String sql, String databaseName, boolean isBatch) throws SQLException {
        HttpRequest httpRequest = HttpRequest.newBuilder(tunnelUri)
            .timeout(requestTimeout)
            .header("User-Agent", userAgent)
            .header("Content-Type", "text/xml; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(getRequestXml(sql, databaseName, isBatch), StandardCharsets.UTF_8))
            .build();
        return getResults(send(httpRequest));
    }

    /**
     * Cancelar: corta la peticion en curso (el tunel la terminara por su cuenta en el servidor).
     */
    public void cancel() {
        CompletableFuture<?> future = runningRequest.get();
        if (future != null) future.cancel(true);
    }

    private byte[] send(HttpRequest httpRequest) throws SQLException {
        CompletableFuture<HttpResponse<byte[]>> future = httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofByteArray());
        runningRequest.set(future);
        try {
            HttpResponse<byte[]> httpResponse = future.get();
            if (httpResponse.statusCode() == 404) {
                throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.HTTP_404));
            }
            if (httpResponse.statusCode() != 200) {
                throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.HTTP_STATUS_X, httpResponse.statusCode()));
            }
            return httpResponse.body();
        }
        catch (CancellationException e) {
            throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.REQUEST_CANCELLED), "70100", e);
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.REQUEST_INTERRUPTED), "70100", e);
        }
        catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof java.net.http.HttpTimeoutException) {
                throw new SQLTimeoutException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NO_ANSWER_IN_X_S, requestTimeout.toSeconds()), cause);
            }
            throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.ERROR_X, cause instanceof IOException && cause.getMessage() == null
                ? cause.getClass().getSimpleName() : cause.getMessage()), cause);
        }
        finally {
            runningRequest.compareAndSet(future, null);
        }
    }

    /**
     * Igual que SQLyog: raiz &lt;xml&gt;, todo en base64 (e='1') para no tener que escapar nada.
     */
    private String getRequestXml(String sql, String databaseName, boolean isBatch) {
        return "<xml>"
            + getEncodedTag("host", host)
            + getEncodedTag("user", userName)
            + getEncodedTag("password", userPassword)
            + getEncodedTag("db", databaseName == null ? "" : databaseName)
            + getEncodedTag("charset", CHARSET)
            + getEncodedTag("port", String.valueOf(port))
            + "<query b='" + (isBatch ? "1" : "0") + "' e='1'>" + getBase64(sql) + "</query>"
            + "</xml>";
    }

    private String getEncodedTag(String tagName, String value) {
        return "<" + tagName + " e='1'>" + getBase64(value) + "</" + tagName + ">";
    }

    private String getBase64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private List<HttpTunnelResult> getResults(byte[] body) throws SQLException {
        Document document = getDocument(body);
        Element root = document.getDocumentElement();
        if (!"xml".equals(root.getTagName())) {
            throw new SQLException(getUnexpectedBodyMessage(new String(body, StandardCharsets.UTF_8)));
        }
        List<HttpTunnelResult> results = new ArrayList<>();
        for (Element resultElement : getChildren(root, "result")) {
            throwIfError(resultElement);
            results.add(getResult(resultElement));
        }
        return results;
    }

    private void throwIfError(Element resultElement) throws SQLException {
        Element errorInfo = getChild(resultElement, "e_i");
        if (errorInfo == null) return;
        Element errorNumber = getChild(errorInfo, "e_n");
        if (errorNumber == null) return;
        int vendorCode;
        try {
            vendorCode = Integer.parseInt(errorNumber.getTextContent().trim());
        }
        catch (NumberFormatException e) {
            vendorCode = 0;
        }
        Element errorDescription = getChild(errorInfo, "e_d");
        throw new SQLException(errorDescription == null ? httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.TUNNEL_ERROR) : errorDescription.getTextContent(), null, vendorCode);
    }

    private HttpTunnelResult getResult(Element resultElement) {
        List<String> columnNames = new ArrayList<>();
        List<String> columnTypes = new ArrayList<>();
        List<String> columnTables = new ArrayList<>();
        Element fieldInfo = getChild(resultElement, "f_i");
        if (fieldInfo != null) {
            for (Element field : getChildren(fieldInfo, "f")) {
                columnNames.add(getChildText(field, "n"));
                columnTypes.add(getChildText(field, "ty").toLowerCase(java.util.Locale.ROOT));
                columnTables.add(getChildText(field, "t"));
            }
        }
        List<List<byte[]>> rows = new ArrayList<>();
        Element rowInfo = getChild(resultElement, "r_i");
        if (rowInfo != null) {
            for (Element row : getChildren(rowInfo, "r")) {
                List<byte[]> cells = new ArrayList<>(columnNames.size());
                for (Element cell : getChildren(row, "c")) {
                    cells.add(getCellBytes(cell));
                }
                rows.add(cells);
            }
        }
        long affectedRows;
        try {
            affectedRows = Long.parseLong(getChildText(resultElement, "a_r").trim());
        }
        catch (NumberFormatException e) {
            affectedRows = 0;
        }
        return HttpTunnelResult.fromPrimitives(Primitives.of(
            "columnNames", columnNames,
            "columnTypes", columnTypes,
            "columnTables", columnTables,
            "rows", rows,
            "hasResultSet", !columnNames.isEmpty(),
            "affectedRows", affectedRows,
            "insertId", getChildText(resultElement, "i_i"),
            "serverVersion", getChildText(resultElement, "s_v")
        ));
    }

    /**
     * &lt;c l="0"&gt;(NULL)&lt;/c&gt; es NULL, &lt;c l="0"&gt;_&lt;/c&gt; la cadena vacia y el resto base64.
     */
    private byte[] getCellBytes(Element cell) {
        String content = cell.getTextContent();
        if ("0".equals(cell.getAttribute("l"))) {
            if ("(NULL)".equals(content)) return null;
            return new byte[0];
        }
        return Base64.getMimeDecoder().decode(content);
    }

    /**
     * Sin DOCTYPE ni entidades externas: la respuesta viene de la red.
     */
    private Document getDocument(byte[] body) throws SQLException {
        try {
            DocumentBuilderFactory documentBuilderFactory = DocumentBuilderFactory.newInstance();
            documentBuilderFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            documentBuilderFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            documentBuilderFactory.setExpandEntityReferences(false);
            DocumentBuilder documentBuilder = documentBuilderFactory.newDocumentBuilder();
            documentBuilder.setErrorHandler(null);
            return documentBuilder.parse(new ByteArrayInputStream(body));
        }
        catch (ParserConfigurationException | SAXException | IOException e) {
            throw new SQLException(getUnexpectedBodyMessage(new String(body, StandardCharsets.UTF_8)), e);
        }
    }

    /**
     * Lo que no es XML del tunel (una pagina HTML de error, un proxy): se ensena el principio, sin etiquetas.
     */
    private String getUnexpectedBodyMessage(String body) {
        String text = body.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_ERROR_BODY_CHARS) text = text.substring(0, MAX_ERROR_BODY_CHARS) + "...";
        return httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.UNEXPECTED_ANSWER_X, text.isEmpty() ? httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.EMPTY) : text);
    }

    private List<Element> getChildren(Element parent, String tagName) {
        List<Element> children = new ArrayList<>();
        NodeList childNodes = parent.getChildNodes();
        for (int i = 0; i < childNodes.getLength(); i++) {
            Node child = childNodes.item(i);
            if (child instanceof Element element && tagName.equals(element.getTagName())) children.add(element);
        }
        return children;
    }

    private Element getChild(Element parent, String tagName) {
        List<Element> children = getChildren(parent, tagName);
        return children.isEmpty() ? null : children.getFirst();
    }

    private String getChildText(Element parent, String tagName) {
        Element child = getChild(parent, tagName);
        return child == null ? "" : child.getTextContent();
    }
}
