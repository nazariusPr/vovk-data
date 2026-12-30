package org.nazarius.VovkORM.api;

import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;

public interface SqlEntityManager extends EntityManager {
    /**
     * Creates or updates the tables of these entities now, if the manager is configured to do so. Otherwise it happens
     * when they are first used, which is too late for statements that are not tied to an entity class, such as {@link
     * #fetchRow(Select)}.
     */
    void register(Class<?>... entities);

    <T> List<T> find(String select, Class<T> clazz);

    <T> List<T> find(Select select, Class<T> clazz);

    <T> List<T> find(Where where, Class<T> clazz);

    <T> Page<T> find(Where where, Pageable pageable, Class<T> clazz);

    Row fetchRow(Select select);

    DataStore fetchStore(Select select);

    <T> int update(Update update);

    <T> int update(T entity, Where where, Class<T> clazz);

    int delete(String delete);

    int delete(Delete delete);

    <T> int delete(Where where, Class<T> clazz);
}
