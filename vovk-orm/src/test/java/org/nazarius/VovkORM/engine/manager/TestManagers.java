package org.nazarius.VovkORM.engine.manager;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataInMemory.engine.manager.DefaultInMemoryEntityManager;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;
import org.nazarius.VovkORM.datasource.BasicDataSource;

/** Empty managers for tests that have to give the same results in every data source */
final class TestManagers {

    enum Kind {
        JDBC,
        CSV,
        JSON,
        XML,
        MEMORY
    }

    private TestManagers() {}

    static EntityManager create(Kind kind, Path directory) {
        Path files = directory.resolve(UUID.randomUUID().toString());
        return switch (kind) {
            case JDBC -> createDatabase();
            case CSV -> new CsvEntityManager(files);
            case JSON -> new JsonEntityManager(files);
            case XML -> new XmlEntityManager(files);
            case MEMORY -> createMemory();
        };
    }

    static EntityManager createMemory() {
        return new DefaultInMemoryEntityManager(new InMemoryStorage(), SchemaMode.UPDATE);
    }

    static EntityManager createDatabase() {
        DataSource dataSource =
                new BasicDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        // Fails early if the database is not available
        try (Connection ignored = dataSource.getConnection()) {
            return new JdbcEntityManager(dataSource, SchemaMode.UPDATE);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
