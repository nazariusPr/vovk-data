package org.nazarius.VovkDataFiles.api;

import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Row;

public interface FileEntityManager<D extends FileDescriptor> extends EntityManager {
    <T> int delete(Predicate<T> predicate, Class<T> clazz);

    <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz);

    <T> boolean register(D descriptor, Class<T> clazz);

    <T> boolean unregister(Class<T> clazz);
}
