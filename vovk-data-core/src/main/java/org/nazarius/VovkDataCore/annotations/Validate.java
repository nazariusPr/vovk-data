package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Validate {
    // Presence
    boolean notNull() default false;

    boolean notEmpty() default false;

    boolean notBlank() default false;

    // Numbers
    long min() default Long.MIN_VALUE;

    long max() default Long.MAX_VALUE;

    boolean positive() default false;

    boolean negative() default false;

    // Strings
    int minLength() default 0;

    int maxLength() default Integer.MAX_VALUE;

    String pattern() default "";

    boolean email() default false;

    boolean url() default false;

    boolean uuid() default false;

    // Time
    boolean past() default false;

    boolean future() default false;
}
