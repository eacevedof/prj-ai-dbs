package modules.explorer.application.getdatabaseoptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class GetDatabaseOptionsResultDto {

    private final Map<String, Object> databaseOptions;
    private final Map<String, List<String>> collationsByCharacterSet;
    private final List<String> owners;

    @SuppressWarnings("unchecked")
    private GetDatabaseOptionsResultDto(Map<String, Object> primitives) {
        this.databaseOptions = primitives.get(ExplorerKeyEnum.DATABASE_OPTIONS) instanceof Map<?, ?> options ? (Map<String, Object>) options : Map.of();
        this.collationsByCharacterSet = primitives.get(ExplorerKeyEnum.COLLATIONS_BY_CHARACTER_SET) instanceof Map<?, ?> collations
            ? (Map<String, List<String>>) collations
            : Map.of();
        List<String> ownerNames = new ArrayList<>();
        if (primitives.get(ExplorerKeyEnum.OWNERS) instanceof List<?> rawOwners) {
            for (Object rawOwner : rawOwners) ownerNames.add(getTrimmedString(rawOwner));
        }
        this.owners = List.copyOf(ownerNames);
    }

    public static GetDatabaseOptionsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetDatabaseOptionsResultDto(primitives);
    }

    /**
     * La BD como DatabaseOptionsEntity.toPrimitives().
     */
    public Map<String, Object> getDatabaseOptions() {
        return databaseOptions;
    }

    /**
     * [juego de caracteres => [cotejamientos...]], el de por defecto de cada juego el primero. En SQL Server, que no
     * tiene juegos, todos bajo "".
     */
    public Map<String, List<String>> getCollationsByCharacterSet() {
        return collationsByCharacterSet;
    }

    /**
     * PostgreSQL: los roles que pueden ser propietarios del esquema; vacio en el resto.
     */
    public List<String> getOwners() {
        return owners;
    }
}
