package org.nazarius.VovkORM.api;

import java.sql.Connection;
import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.common.Where;

public interface SqlEntityReader {
    <T> List<T> read(Connection connection, TableMetadata<T> metadata, String sql);

    <T> List<T> read(Connection connection, TableMetadata<T> metadata, Select select);

    <T> List<T> read(Connection connection, TableMetadata<T> metadata, Where where);

    <T> Page<T> read(Connection connection, TableMetadata<T> metadata, Where where, Pageable pageable);

    <T> List<T> readAll(Connection connection, TableMetadata<T> metadata);

    <T> Page<T> readPage(Connection connection, TableMetadata<T> metadata, Pageable pageable);

    <T> T readById(Connection connection, TableMetadata<T> metadata, Object id);

    Row fetchRow(Connection connection, Select select);

    DataStore fetchStore(Connection connection, Select select);

    <T> DataStore fetchStore(Connection connection, TableMetadata<T> metadata);
}
