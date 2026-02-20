package org.nazarius.VovkDataCore.api;

import org.nazarius.VovkDataCore.engine.validator.ValidationResult;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

@FunctionalInterface
public interface EntityValidator {
    <T> ValidationResult validate(T entity, TableMetadata<T> metadata);

    default <T> void validateOrThrow(T entity, TableMetadata<T> metadata) {
        ValidationResult result = validate(entity, metadata);
        if (!result.isValid()) {
            throw new IllegalArgumentException(
                    "Validation failed for " + metadata.getClazz().getSimpleName() + ": " + result.getMessage());
        }
    }
}
