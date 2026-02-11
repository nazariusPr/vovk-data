package org.nazarius.VovkDataCore.api;

import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface EntityScanner {
    <T> TableMetadata<T> scan(Class<T> clazz);
}
