package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The foreign key column on the owning side of a relationship */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface JoinColumn {
    /** By default the field name, an underscore and the primary key column of the related entity: {@code profile_id} */
    String name() default "";
}
