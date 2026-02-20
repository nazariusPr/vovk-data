package org.nazarius.VovkORM.api;

import java.sql.Connection;
import org.nazarius.VovkDataCore.api.EntityPersister;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;

public interface SqlEntityPersister extends EntityPersister<Connection> {

    int delete(Connection connection, String delete);

    int delete(Connection connection, Delete delete);

    <T> int delete(Connection connection, TableMetadata<T> metadata, Where where);

    int update(Connection connection, Update update);

    <T> int update(Connection connection, TableMetadata<T> metadata, T entity, Where where);
}
