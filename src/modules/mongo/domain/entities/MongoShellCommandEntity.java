package modules.mongo.domain.entities;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Una linea de la consola de MongoDB ya partida: que tipo de orden es y, si va contra una coleccion, su metodo con los
 * argumentos (cada uno JSON tal cual, sin parsear: lo parsea el driver) y la cadena de modificadores
 * (.sort({...}).limit(10)).
 *
 * type:      MongoShellCommandTypeEnum: RUN_COMMAND, SHOW_DATABASES, SHOW_COLLECTIONS, USE, DROP_DATABASE o COLLECTION_METHOD
 * name:      la coleccion (COLLECTION_METHOD) o la BD (USE)
 * method:    el metodo de la coleccion (find, insertOne...) o "" si no aplica
 * arguments: los argumentos del metodo (o el documento de RUN_COMMAND) como JSON
 * modifiers: la cadena tras el metodo: [nombre, argumento JSON] en orden
 */
public final class MongoShellCommandEntity {

    private final String type;
    private final String name;
    private final String method;
    private final List<String> arguments;
    private final List<List<String>> modifiers;

    private MongoShellCommandEntity(Map<String, Object> primitives) {
        this.type = getUntrimmedString(primitives.get("type"));
        this.name = getUntrimmedString(primitives.get("name"));
        this.method = getUntrimmedString(primitives.get("method"));
        this.arguments = getList(primitives.get("arguments"));
        this.modifiers = getList(primitives.get("modifiers"));
    }

    public static MongoShellCommandEntity fromPrimitives(Map<String, Object> primitives) {
        return new MongoShellCommandEntity(primitives);
    }

    @SuppressWarnings("unchecked")
    private <T> List<T> getList(Object value) {
        return value instanceof List<?> list ? (List<T>) list : List.of();
    }

    public String getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public String getMethod() {
        return method;
    }

    public List<String> getArguments() {
        return arguments;
    }

    public List<List<String>> getModifiers() {
        return modifiers;
    }

    /**
     * Igualdad por valor (como el record que era): el editor de tablas compara lo original con lo editado.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MongoShellCommandEntity that)) return false;
        return Objects.equals(type, that.type)
            && Objects.equals(name, that.name)
            && Objects.equals(method, that.method)
            && Objects.equals(arguments, that.arguments)
            && Objects.equals(modifiers, that.modifiers);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, name, method, arguments, modifiers);
    }
}
