package org.nazarius.VovkORM.engine.manager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;

/** Counts the statements that are prepared through a data source */
final class CountingDataSource {
    private CountingDataSource() {}

    private interface Call {
        Object handle(Method method, Object[] args) throws Throwable;
    }

    static DataSource wrap(DataSource dataSource, AtomicInteger statements) {
        return proxy(DataSource.class, (method, args) -> {
            Object result = invoke(dataSource, method, args);
            return result instanceof Connection connection ? wrap(connection, statements) : result;
        });
    }

    private static Connection wrap(Connection connection, AtomicInteger statements) {
        return proxy(Connection.class, (method, args) -> {
            if (method.getName().equals("prepareStatement")) {
                statements.incrementAndGet();
            }
            return invoke(connection, method, args);
        });
    }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> call.handle(method, args)));
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
