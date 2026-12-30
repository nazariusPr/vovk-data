package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;

/**
 * The entities that refer to this one through a {@link ManyToOne} field. The field must be a {@code List}, {@code Set}
 * or {@code Collection}:
 *
 * <pre>{@code
 * public class Customer {
 *     @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL)
 *     private List<Order> orders = new ArrayList<>();
 * }
 *
 * public class Order {
 *     @ManyToOne
 *     private Customer customer;
 * }
 * }</pre>
 *
 * <p>This side stores nothing. An entity added to the collection must also refer back ({@code order.customer}), and
 * removing one from the collection neither deletes it nor clears its reference.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OneToMany {
    /** Name of the {@link ManyToOne} field in the related entity */
    String mappedBy();

    /** Whether the collection is read at once or when it is first used. A loaded collection is never null. */
    FetchType fetch() default FetchType.LAZY;

    /** Operations passed on to the entities in the collection; none by default */
    CascadeType[] cascade() default {};
}
