package org.nazarius.VovkDataInMemory.api;

import java.util.List;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityReader;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface InMemoryEntityReader extends EntityReader<Storage> {
    <T> List<T> find(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate);

    <T> Row fetchRow(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate);
}
