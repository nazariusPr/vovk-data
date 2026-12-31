package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Column {
    String name() default "";

    boolean nullable() default true;

    int length() default 255;

    /**
     * Whether two entities cannot have the same value here; null can repeat. A database only checks this if its table has
     * such a constraint, as tables created by the library do. In a CSV file an empty text counts as null.
     */
    boolean unique() default false;
}
