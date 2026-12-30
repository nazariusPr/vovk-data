package org.nazarius.VovkORM.sql.builder;

import org.nazarius.VovkORM.sql.dialect.Dialect;

public interface SQLBuilder {
    /** SQL with values inlined as literals. Meant for logging and inspection, not for execution. */
    String toSQL(Dialect dialect);

    /** SQL with placeholders and separate values. This is what gets executed. */
    SqlStatement toStatement(Dialect dialect);
}
