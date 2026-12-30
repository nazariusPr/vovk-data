package org.nazarius.VovkDataCore.engine.relation;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.function.Supplier;

/** Reads a collection of related entities once, when any of its methods is called */
final class LazyCollection implements InvocationHandler {
    private Supplier<Collection<Object>> source;
    private Collection<Object> target;

    private LazyCollection(Supplier<Collection<Object>> source) {
        this.source = source;
    }

    /** @param type the collection interface to implement */
    static Object create(Class<?> type, Supplier<Collection<Object>> source) {
        return Proxy.newProxyInstance(
                LazyCollection.class.getClassLoader(), new Class<?>[] {type}, new LazyCollection(source));
    }

    /** The handler behind a lazy collection; null for anything else */
    static LazyCollection of(Object value) {
        return value != null
                        && Proxy.isProxyClass(value.getClass())
                        && Proxy.getInvocationHandler(value) instanceof LazyCollection lazy
                ? lazy
                : null;
    }

    synchronized boolean isLoaded() {
        return target != null;
    }

    synchronized Collection<Object> load() {
        if (target == null) {
            target = source.get();
            source = null;
        }
        return target;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(load(), args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
