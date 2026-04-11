package org.nazarius.VovkDataCore.engine.cache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class L1CacheManager {
    private final Map<Class<?>, Map<Object, Object>> l1Cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    protected <T> T cacheGet(Object id, Class<T> clazz) {
        Map<Object, Object> entityMap = l1Cache.get(clazz);
        return entityMap == null ? null : (T) entityMap.get(id);
    }

    protected <T> void cachePut(Object id, T entity, Class<T> clazz) {
        l1Cache.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>()).put(id, entity);
    }

    protected <T> void cacheEvict(Object id, Class<T> clazz) {
        Map<Object, Object> entityMap = l1Cache.get(clazz);

        if (entityMap != null) {
            entityMap.remove(id);

            if (entityMap.isEmpty()) {
                l1Cache.remove(clazz);
            }
        }
    }

    protected void cacheClear(Class<?> clazz) {
        l1Cache.remove(clazz);
    }

    protected void cacheClearAll() {
        l1Cache.clear();
    }
}
