package modules.mongo.domain.services;

import java.util.ArrayList;
import java.util.List;

import org.bson.Document;

import static core.config.Global.__;

import modules.mongo.domain.enums.MongoConfigEnum;
import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.enums.MongoShellMethodEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;

/**
 * El resultado de una orden de la consola de MongoDB como texto, con el formato de mongosh: los repositorios de la
 * consola (por el driver o por el tunel HTTP) devuelven los datos y aqui se les da forma segun la orden.
 */
public final class MongoShellResultFormatter {

    private static final double BYTES_PER_KIB = 1024.0;

    private final MongoDocumentFormatter mongoDocumentFormatter;

    private MongoShellResultFormatter() {
        this.mongoDocumentFormatter = MongoDocumentFormatter.getInstance();
    }

    public static MongoShellResultFormatter getInstance() {
        return new MongoShellResultFormatter();
    }

    /**
     * show dbs: [name, sizeOnDisk] de cada BD; show collections: los nombres; un metodo de coleccion: lo que da el
     * driver (documentos, un documento o null, un numero, el nombre del indice...); runCommand y dropDatabase: la
     * respuesta.
     */
    public String getText(MongoShellCommandEntity command, Object result) {
        return switch (command.getType()) {
            case MongoShellCommandTypeEnum.SHOW_DATABASES -> getDatabasesText(getDocuments(result));
            case MongoShellCommandTypeEnum.SHOW_COLLECTIONS -> String.join("\n", getTexts(result));
            case MongoShellCommandTypeEnum.COLLECTION_METHOD -> getMethodText(command.getMethod(), result);
            default -> getValueText(result);
        };
    }

    private String getMethodText(String method, Object result) {
        if (MongoShellMethodEnum.CURSOR_METHODS.contains(method)) return getDocumentsText(getDocuments(result));
        return switch (method) {
            case MongoShellMethodEnum.DISTINCT -> mongoDocumentFormatter.getPrettyValueText(result);
            case MongoShellMethodEnum.CREATE_INDEX -> "\"" + result + "\"";
            default -> getValueText(result);
        };
    }

    /**
     * Un documento con sangria; null, un numero o un booleano tal cual.
     */
    private String getValueText(Object result) {
        if (result instanceof Document document) return mongoDocumentFormatter.getPrettyJson(document);
        return String.valueOf(result);
    }

    private String getDocumentsText(List<Document> documents) {
        if (documents.isEmpty()) return __("(sin documentos)");
        List<String> texts = new ArrayList<>();
        for (Document document : documents.subList(0, Math.min(documents.size(), MongoConfigEnum.CONSOLE_MAX_RESULTS))) texts.add(mongoDocumentFormatter.getPrettyJson(document));
        return String.join("\n", texts) + "\n" + __("({0} documento(s))", documents.size());
    }

    private String getDatabasesText(List<Document> databases) {
        List<String> lines = new ArrayList<>();
        for (Document database : databases) {
            long sizeOnDisk = database.get("sizeOnDisk") instanceof Number number ? number.longValue() : 0;
            lines.add(String.format("%-20s %10.2f KiB", database.getString("name"), sizeOnDisk / BYTES_PER_KIB));
        }
        return String.join("\n", lines);
    }

    private List<Document> getDocuments(Object result) {
        List<Document> documents = new ArrayList<>();
        if (result instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Document document) documents.add(document);
            }
        }
        return documents;
    }

    private List<String> getTexts(Object result) {
        List<String> texts = new ArrayList<>();
        if (result instanceof List<?> items) {
            for (Object item : items) texts.add(String.valueOf(item));
        }
        return texts;
    }
}
