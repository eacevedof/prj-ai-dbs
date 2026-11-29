package modules.explorer.domain.mothers;

import java.util.List;

import modules.shared.domain.Primitives;

import modules.explorer.domain.enums.ForeignKeyActionEnum;
import modules.explorer.domain.enums.TableIndexTypeEnum;
import modules.explorer.domain.entities.TableColumnEntity;
import modules.explorer.domain.entities.TableDefinitionEntity;
import modules.explorer.domain.entities.TableForeignKeyEntity;
import modules.explorer.domain.entities.TableIndexEntity;

/**
 * Tablas para "Crear tabla": orders con id auto incremental, customer_id con indice y clave foranea a customers(id), y
 * total con UNIQUE (total, id).
 */
public final class TableDefinitionMother {

    private TableDefinitionMother() {
    }

    public static TableDefinitionEntity getOrders(String idType, String totalComment, String tableComment) {
        return new TableDefinitionEntity(
            "orders",
            List.of(
                TableColumnEntity.fromPrimitives(Primitives.of("originalName", "", "name", "id", "dataType", idType, "length", "", "isUnsigned", false, "isZerofill", false, "isNotNull", true, "isAutoIncrement", true, "defaultSql", "", "onUpdateSql", "", "characterSet", "", "collation", "", "comment", "", "isGenerated", false)),
                TableColumnEntity.fromPrimitives(Primitives.of("originalName", "", "name", "customer_id", "dataType", "int", "length", "", "isUnsigned", false, "isZerofill", false, "isNotNull", false, "isAutoIncrement", false, "defaultSql", "", "onUpdateSql", "", "characterSet", "", "collation", "", "comment", "", "isGenerated", false)),
                TableColumnEntity.fromPrimitives(Primitives.of("originalName", "", "name", "total", "dataType", "decimal", "length", "10,2", "isUnsigned", false, "isZerofill", false, "isNotNull", true, "isAutoIncrement", false, "defaultSql", "0", "onUpdateSql", "", "characterSet", "", "collation", "", "comment", totalComment, "isGenerated", false))
            ),
            List.of("id"),
            List.of(
                TableIndexEntity.fromPrimitives(Primitives.of("originalName", "", "name", "ix_orders_customer", "indexType", TableIndexTypeEnum.INDEX, "columns", List.of("customer_id"))),
                TableIndexEntity.fromPrimitives(Primitives.of("originalName", "", "name", "uq_orders_total", "indexType", TableIndexTypeEnum.UNIQUE, "columns", List.of("total", "id")))
            ),
            List.of(TableForeignKeyEntity.fromPrimitives(Primitives.of("originalName", "", "name", "fk_orders_customer", "columns", List.of("customer_id"), "referencedTable", "customers", "referencedColumns", List.of("id"), "onDelete", ForeignKeyActionEnum.CASCADE, "onUpdate", ForeignKeyActionEnum.RESTRICT))),
            "", "", tableComment, "", ""
        );
    }
}
