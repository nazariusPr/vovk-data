package org.nazarius.VovkDataCore.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A primary key of several columns, one for each field of the key class. It is used instead of {@link PrimaryKey}:
 *
 * <pre>{@code
 * public record OrderItemId(@Column(name = "order_id") Long orderId, @Column(name = "product_id") Long productId) {}
 *
 * public class OrderItem {
 *     @EmbeddedId
 *     private OrderItemId id;
 * }
 *
 * manager.findById(new OrderItemId(1L, 2L), OrderItem.class);
 * }</pre>
 *
 * <p>The key class is a record, or a class with a no-argument constructor, {@code equals} and {@code hashCode}. Its
 * values are never generated: set them before saving, or take them from a related entity with {@link MapsId}.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EmbeddedId {}
