package org.nazarius.VovkDataCore.api;

import java.util.Collection;
import java.util.List;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

public interface EntityManager {
    <T> int save(T entity, Class<T> clazz);

    <T> int saveAll(Collection<T> entities, Class<T> clazz);

    <T> int update(T entity, Class<T> clazz);

    <T> Page<T> readPage(Pageable pageable, Class<T> clazz);

    <T> List<T> findAll(Class<T> clazz);

    <T> T findById(Object id, Class<T> clazz);

    <T> AbstractQuery<T> query(Class<T> clazz);

    // TO DO : make it independent of clazz ?
    <T> DataStore fetchStore(Class<T> clazz);

    <T> int deleteById(Object id, Class<T> clazz);

    <T> int deleteByIds(Collection<Object> ids, Class<T> clazz);

    <T> int delete(T entity, Class<T> clazz);

    <T> int deleteAll(Class<T> clazz);
}
