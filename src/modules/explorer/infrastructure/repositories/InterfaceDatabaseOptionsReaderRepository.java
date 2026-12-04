package modules.explorer.infrastructure.repositories;

import java.sql.SQLException;
import java.util.Map;

import modules.explorer.domain.entities.DatabaseOptionsEntity;

/**
 * Lo que lee el "Alter Database" en cada motor (MySQL/MariaDB, PostgreSQL y SQL Server): las opciones de la BD y lo que
 * se puede elegir en el dialogo. DatabaseOptionsReaderRepositoryFactory elige la implementacion por motor.
 */
public interface InterfaceDatabaseOptionsReaderRepository {

    /**
     * null si la BD no existe.
     */
    DatabaseOptionsEntity getDatabaseOptions(String databaseName) throws SQLException;

    /**
     * Lo que se puede elegir en el dialogo, con las claves de ExplorerKeyEnum: los cotejamientos por juego de caracteres
     * (MySQL/MariaDB y SQL Server, que los tiene bajo el juego "") o los propietarios posibles (PostgreSQL).
     */
    Map<String, Object> getDatabaseOptionsChoices() throws SQLException;
}
