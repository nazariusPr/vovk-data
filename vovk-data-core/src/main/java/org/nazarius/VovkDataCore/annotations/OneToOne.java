package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;

/**
 * A reference to exactly one other entity.
 *
 * <p>The owning side stores the foreign key, see {@link JoinColumn}. The other side, if there is one, names the owning
 * field in {@link #mappedBy()} and stores nothing, so only changes made on the owning side are saved:
 *
 * <pre>{@code
 * public class User {
 *     @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
 *     @JoinColumn(name = "profile_id")
 *     private Profile profile;
 * }
 *
 * public class Profile {
 *     @OneToOne(mappedBy = "profile")
 *     private User user;
 * }
 * }</pre>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OneToOne {
    /**
     * Whether the related entity is loaded at once or on first use.
     *
     * <p>A lazy entity is a generated subclass that loads itself when one of its methods is called, except for the
     * getter of its primary key. Reading its fields directly does not load it, so use getters. The entity class and its
     * methods must not be final.
     */
    FetchType fetch() default FetchType.EAGER;

    /** Operations passed on to the related entity; none by default */
    CascadeType[] cascade() default {};

    /** Name of the field that owns the relationship in the related entity; empty on the owning side */
    String mappedBy() default "";

    /** Whether the owning side may be saved without a related entity */
    boolean optional() default true;
}
