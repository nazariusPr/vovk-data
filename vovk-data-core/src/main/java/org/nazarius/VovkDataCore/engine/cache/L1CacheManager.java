package org.nazarius.VovkDataCore.engine.cache;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public abstract class L1CacheManager {
    private final Map<Class<?>, Map<Object, Object>> l1Cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    protected <T> T cacheGet(Object id, Class<T> clazz) {
        Map<Object, Object> entityMap = l1Cache.get(clazz);
        Object cached = entityMap == null ? null : entityMap.get(id);
        return cached == null ? null : (T) copyOf(cached);
    }

    protected <T> void cachePut(Object id, T entity, Class<T> clazz) {
        // Related entities change on their own, and a cached copy would keep serving their old state
        // (and a composite key can be an object that the caller still changes)
        TableMetadata<T> metadata = DefaultEntityScanner.scanStatic(clazz);
        boolean uncacheable =
                !metadata.getRelations().isEmpty() || metadata.getPrimaryKey() instanceof CompositeKeyMetadata;
        Object copy = uncacheable ? null : copyOf(LazyEntities.unwrap(entity));
        if (copy == null) {
            cacheEvict(id, clazz);
            return;
        }
        l1Cache.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>()).put(id, copy);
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

    // Shallow copy; returns null when the entity cannot be copied, so it is simply not cached
    private static Object copyOf(Object entity) {
        try {
            Constructor<?> constructor = entity.getClass().getDeclaredConstructor();
            constructor.setAccessible(true);
            Object copy = constructor.newInstance();

            for (Class<?> type = entity.getClass(); type != Object.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        field.set(copy, field.get(entity));
                    }
                }
            }
            return copy;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
