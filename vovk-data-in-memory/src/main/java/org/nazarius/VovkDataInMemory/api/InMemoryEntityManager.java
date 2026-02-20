package org.nazarius.VovkDataInMemory.api;

import org.nazarius.VovkDataCore.api.EntityManager;

public interface InMemoryEntityManager extends EntityManager {
    <T> boolean register(Class<T> clazz);
}
