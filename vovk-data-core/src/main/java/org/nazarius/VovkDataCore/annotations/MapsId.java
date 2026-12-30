package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@link ManyToOne} or {@link OneToOne} field whose foreign key is also a part of the {@link EmbeddedId}. Both
 * share one column, and saving fills that part of the key from the related entity:
 *
 * <pre>{@code
 * @EmbeddedId
 * private OrderItemId id;
 *
 * @ManyToOne
 * @MapsId("orderId")
 * private Order order;
 * }</pre>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface MapsId {
    /** Name of the field in the key class */
    String value();
}
