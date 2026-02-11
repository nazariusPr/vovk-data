package org.nazarius.VovkORM.api;

import java.sql.Connection;
import java.util.Collection;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;

public interface SqlEntityPersister {
    <T> int deleteById(Connection connection, TableMetadata<T> metadata, Object id);

    <T> int delete(Connection connection, TableMetadata<T> metadata, T entity);

    int delete(Connection connection, String delete);

    int delete(Connection connection, Delete delete);

    <T> int delete(Connection connection, TableMetadata<T> metadata, Where where);

    <T> int update(Connection connection, TableMetadata<T> metadata, T entity);

    int update(Connection connection, Update update);

    <T> int update(Connection connection, TableMetadata<T> metadata, T entity, Where where);

    <T> int insert(Connection connection, TableMetadata<T> metadata, T entity);

    <T> int insert(Connection connection, TableMetadata<T> metadata, Collection<T> entity);
}
