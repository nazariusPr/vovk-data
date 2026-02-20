package org.nazarius.VovkORM.api;

import java.sql.Connection;
import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityReader;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.common.Where;

public interface SqlEntityReader extends EntityReader<Connection> {
    <T> List<T> find(Connection connection, TableMetadata<T> metadata, String sql);

    <T> List<T> find(Connection connection, TableMetadata<T> metadata, Select select);

    <T> List<T> find(Connection connection, TableMetadata<T> metadata, Where where);

    <T> Page<T> find(Connection connection, TableMetadata<T> metadata, Where where, Pageable pageable);

    Row fetchRow(Connection connection, Select select);

    DataStore fetchStore(Connection connection, Select select);
}
