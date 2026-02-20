package org.nazarius.VovkDataInMemory.engine.persister;

import java.util.Collection;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.api.Storage;

public class DefaultInMemoryEntityPersister implements InMemoryEntityPersister {
    private EntityValidator validator;

    public DefaultInMemoryEntityPersister(EntityValidator validator) {
        this.validator = validator;
    }

    @Override
    public <T> int delete(Storage source, TableMetadata<T> metadata, T entity) {
        return 0;
    }

    @Override
    public <T> int deleteById(Storage source, TableMetadata<T> metadata, Object id) {
        return 0;
    }

    @Override
    public <T> int update(Storage source, TableMetadata<T> metadata, T entity) {
        return 0;
    }

    @Override
    public <T> int insert(Storage source, TableMetadata<T> metadata, T entity) {
        return 0;
    }

    @Override
    public <T> int insert(Storage source, TableMetadata<T> metadata, Collection<T> entity) {
        return 0;
    }

    public void setValidator(EntityValidator validator) {
        this.validator = validator;
    }
}
