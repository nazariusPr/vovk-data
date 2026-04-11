package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;
import org.nazarius.VovkDataCore.api.EntityManager;

// TO DO : add method with predicate
public interface InMemoryEntityManager extends EntityManager {
    <T> boolean register(Class<T> clazz);

    <T> boolean register(Collection<T> entities, Class<T> clazz);

    <T> boolean unregister(Class<T> clazz);
}
