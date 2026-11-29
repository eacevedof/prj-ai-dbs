package modules.mongo.application.renamedatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

public final class RenameMongoDatabaseResultDto {

    private final String newDatabaseName;
    private final int movedCollections;

    private RenameMongoDatabaseResultDto(Map<String, Object> primitives) {
        this.newDatabaseName = getTrimmedString(primitives.get("newDatabaseName"));
        this.movedCollections = getInt(primitives.get("movedCollections"));
    }

    public static RenameMongoDatabaseResultDto fromPrimitives(Map<String, Object> primitives) {
        return new RenameMongoDatabaseResultDto(primitives);
    }

    public String getNewDatabaseName() {
        return newDatabaseName;
    }

    public int getMovedCollections() {
        return movedCollections;
    }
}
