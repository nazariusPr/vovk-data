package org.nazarius.VovkDataCore.enums;

/**
 * What to do with a copied entity whose primary key already exists in the target. A value that has to be unique, but
 * belongs to an entity with another primary key, makes the copy fail in every mode.
 */
public enum ConflictMode {
    /** Copy nothing and throw an exception */
    FAIL,

    /** Keep the entity in the target */
    SKIP,

    /** Overwrite the entity in the target */
    REPLACE
}
