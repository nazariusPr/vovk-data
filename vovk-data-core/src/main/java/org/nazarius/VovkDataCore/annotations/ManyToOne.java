package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;

/**
 * A reference to an entity that others may refer to as well. This side stores the foreign key, see {@link JoinColumn}.
 * The other side can list the referring entities with {@link OneToMany}.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ManyToOne {
    /** Whether the related entity is loaded at once or on first use, see {@link OneToOne#fetch()} */
    FetchType fetch() default FetchType.EAGER;

    /**
     * Operations passed on to the related entity; none by default. {@link CascadeType#REMOVE} is rarely right here,
     * because other entities may still refer to it.
     */
    CascadeType[] cascade() default {};

    /** Whether the entity may be saved without a related one */
    boolean optional() default true;
}
