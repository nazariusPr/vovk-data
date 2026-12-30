package org.nazarius.VovkDataCore.enums;

/**
 * What a manager may do when the place where entities are stored (a table or a file) does not fit them. No mode ever
 * deletes data, or changes or removes a column that already exists.
 */
public enum SchemaMode {
    /** Nothing: tables and files have to exist */
    NONE,

    /** Create missing tables and files, and leave existing ones alone */
    CREATE_MISSING,

    /** Create missing tables and files, and add missing columns to existing ones */
    UPDATE
}
