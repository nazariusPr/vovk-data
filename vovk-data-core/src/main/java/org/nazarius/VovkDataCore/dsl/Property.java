package org.nazarius.VovkDataCore.dsl;

import java.io.Serializable;

/**
 * A field of an entity, given as a reference to its getter: {@code User::getAge}. Getters named {@code getAge},
 * {@code isActive} and {@code age} are recognized. A lambda such as {@code user -> user.getAge()} does not work.
 *
 * @param <T> the entity
 * @param <R> type of the field
 */
@FunctionalInterface
public interface Property<T, R> extends Serializable {
    R get(T entity);
}
