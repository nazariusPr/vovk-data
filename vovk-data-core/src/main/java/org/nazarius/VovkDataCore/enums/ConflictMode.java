package org.nazarius.VovkDataCore.enums;

/** What to do with a copied entity whose primary key already exists in the target */
public enum ConflictMode {
    /** Copy nothing and throw an exception */
    FAIL,

    /** Keep the entity in the target */
    SKIP,

    /** Overwrite the entity in the target */
    REPLACE
}
