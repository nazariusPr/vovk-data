package org.nazarius.VovkDataCore.engine.relation;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.Supplier;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;

/** Loads the entity behind a proxy once and forwards method calls to it */
public final class LazyLoader implements InvocationHandler {
    private final Object id;
    private final ColumnMetadata primaryKey;
    private Supplier<Object> source;
    private Object target;

    LazyLoader(Object id, ColumnMetadata primaryKey, Supplier<Object> source) {
        this.id = id;
        this.primaryKey = primaryKey;
        this.source = source;
    }

    public Object getId() {
        return id;
    }

    public synchronized boolean isLoaded() {
        return target != null;
    }

    public synchronized Object load() {
        if (target == null) {
            target = source.get();
            source = null;
        }
        return target;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (isPrimaryKeyGetter(method) && !isLoaded()) {
            return id;
        }

        // Without an equals of its own the entity is compared by identity, and the identity is that of the proxy
        boolean fromObject = method.getDeclaringClass() == Object.class;
        if (method.getName().equals("equals") && method.getParameterCount() == 1) {
            if (proxy == args[0]) {
                return true;
            }
            if (fromObject) {
                return false;
            }
        }
        if (fromObject && method.getName().equals("hashCode")) {
            return System.identityHashCode(proxy);
        }

        Object entity = load();
        try {
            method.setAccessible(true);
            Object result = method.invoke(entity, args);
            return result == entity ? proxy : result;
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private boolean isPrimaryKeyGetter(Method method) {
        String field = primaryKey.getField().getName();
        String getter = "get" + Character.toUpperCase(field.charAt(0)) + field.substring(1);

        return method.getParameterCount() == 0
                && method.getReturnType() == primaryKey.getType()
                && (method.getName().equals(getter) || method.getName().equals(field));
    }
}
