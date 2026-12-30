package org.nazarius.VovkDataCore.enums;

/** When related entities are loaded */
public enum FetchType {
    /** Together with the entity that has the relationship */
    EAGER,

    /** On the first call of a method of the related entity or collection */
    LAZY
}
