package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Row;

public interface InMemoryEntityManager extends EntityManager {
    <T> boolean register(Class<T> clazz);

    <T> boolean register(Collection<T> entities, Class<T> clazz);

    <T> boolean unregister(Class<T> clazz);

    <T> int deleteWhere(Predicate<T> predicate, Class<T> clazz);

    /** A copy of the first matching row, or null if there is none */
    <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz);
}
