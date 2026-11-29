package modules.explorer.domain.entities;

import java.util.Map;
import java.util.Objects;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Una columna en el editor de tablas (MySQL/MariaDB), partida como en el "Alter Table" de SQLyog: tipo base, longitud o
 * valores ("80", "10,2", "'a','b'"), flags, DEFAULT como fragmento SQL tal cual va tras DEFAULT ("'pendiente'", "0",
 * "NULL", "CURRENT_TIMESTAMP"; vacio = sin DEFAULT) y ON UPDATE igual. Los textos NO se recortan: el nombre se valida
 * tal cual (un espacio es un nombre invalido) y el DEFAULT es SQL literal.
 *
 * originalName:  el nombre en la BD; vacio en una columna nueva
 * characterSet:  y collation: los de la columna (se repiten al redefinirla para no perderlos); vacios si no tiene
 * isGenerated:   columna calculada: se ve pero no se edita (su expresion no se rehace)
 */
public final class TableColumnEntity {

    private final String originalName;
    private final String name;
    private final String dataType;
    private final String length;
    private final boolean isUnsigned;
    private final boolean isZerofill;
    private final boolean isNotNull;
    private final boolean isAutoIncrement;
    private final String defaultSql;
    private final String onUpdateSql;
    private final String characterSet;
    private final String collation;
    private final String comment;
    private final boolean isGenerated;

    private TableColumnEntity(Map<String, Object> primitives) {
        this.originalName = getUntrimmedString(primitives.get("originalName"));
        this.name = getUntrimmedString(primitives.get("name"));
        this.dataType = getUntrimmedString(primitives.get("dataType"));
        this.length = getUntrimmedString(primitives.get("length"));
        this.isUnsigned = getBool(primitives.get("isUnsigned"));
        this.isZerofill = getBool(primitives.get("isZerofill"));
        this.isNotNull = getBool(primitives.get("isNotNull"));
        this.isAutoIncrement = getBool(primitives.get("isAutoIncrement"));
        this.defaultSql = getUntrimmedString(primitives.get("defaultSql"));
        this.onUpdateSql = getUntrimmedString(primitives.get("onUpdateSql"));
        this.characterSet = getUntrimmedString(primitives.get("characterSet"));
        this.collation = getUntrimmedString(primitives.get("collation"));
        this.comment = getUntrimmedString(primitives.get("comment"));
        this.isGenerated = getBool(primitives.get("isGenerated"));
    }

    public static TableColumnEntity fromPrimitives(Map<String, Object> primitives) {
        return new TableColumnEntity(primitives);
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getName() {
        return name;
    }

    public String getDataType() {
        return dataType;
    }

    public String getLength() {
        return length;
    }

    public boolean isUnsigned() {
        return isUnsigned;
    }

    public boolean isZerofill() {
        return isZerofill;
    }

    public boolean isNotNull() {
        return isNotNull;
    }

    public boolean isAutoIncrement() {
        return isAutoIncrement;
    }

    public String getDefaultSql() {
        return defaultSql;
    }

    public String getOnUpdateSql() {
        return onUpdateSql;
    }

    public String getCharacterSet() {
        return characterSet;
    }

    public String getCollation() {
        return collation;
    }

    public String getComment() {
        return comment;
    }

    public boolean isGenerated() {
        return isGenerated;
    }

    public boolean isNew() {
        return originalName.isEmpty();
    }

    public TableColumnEntity withName(String newName) {
        Map<String, Object> primitives = toPrimitives();
        primitives.put("name", newName);
        return TableColumnEntity.fromPrimitives(primitives);
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "originalName", originalName,
            "name", name,
            "dataType", dataType,
            "length", length,
            "isUnsigned", isUnsigned,
            "isZerofill", isZerofill,
            "isNotNull", isNotNull,
            "isAutoIncrement", isAutoIncrement,
            "defaultSql", defaultSql,
            "onUpdateSql", onUpdateSql,
            "characterSet", characterSet,
            "collation", collation,
            "comment", comment,
            "isGenerated", isGenerated
        );
    }

    /**
     * Igualdad por valor (como el record que era): el editor de tablas compara lo original con lo editado.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TableColumnEntity that)) return false;
        return Objects.equals(originalName, that.originalName)
            && Objects.equals(name, that.name)
            && Objects.equals(dataType, that.dataType)
            && Objects.equals(length, that.length)
            && isUnsigned == that.isUnsigned
            && isZerofill == that.isZerofill
            && isNotNull == that.isNotNull
            && isAutoIncrement == that.isAutoIncrement
            && Objects.equals(defaultSql, that.defaultSql)
            && Objects.equals(onUpdateSql, that.onUpdateSql)
            && Objects.equals(characterSet, that.characterSet)
            && Objects.equals(collation, that.collation)
            && Objects.equals(comment, that.comment)
            && isGenerated == that.isGenerated;
    }

    @Override
    public int hashCode() {
        return Objects.hash(originalName, name, dataType, length, isUnsigned, isZerofill, isNotNull, isAutoIncrement, defaultSql, onUpdateSql, characterSet, collation, comment, isGenerated);
    }
}
