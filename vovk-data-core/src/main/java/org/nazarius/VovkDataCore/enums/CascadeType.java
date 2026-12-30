package org.nazarius.VovkDataCore.enums;

/** Operations that are passed on to a related entity */
public enum CascadeType {
    /** Every operation below */
    ALL,

    /** Saving or updating an entity also saves a related entity that is not stored yet */
    PERSIST,

    /** Updating an entity also updates the related entity, or saves it if it is not stored yet */
    MERGE,

    /** Deleting an entity also deletes the related entity */
    REMOVE
}
