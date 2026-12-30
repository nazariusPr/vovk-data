package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemoryOneToManyTest {

    public static class Customer {
        @PrimaryKey
        private Long id;

        private String name;

        @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL)
        private List<Order> orders = new ArrayList<>();

        public Customer() {}

        Customer(String name, String... items) {
            this.name = name;
            for (String item : items) {
                orders.add(new Order(item, this));
            }
        }
    }

    public static class Order {
        @PrimaryKey
        private Long id;

        private String item;

        @ManyToOne
        private Customer customer;

        public Order() {}

        Order(String item, Customer customer) {
            this.item = item;
            this.customer = customer;
        }
    }

    private final DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(new InMemoryStorage());

    @BeforeEach
    void register() {
        manager.register(Customer.class);
        manager.register(Order.class);
    }

    private static List<String> items(Customer customer) {
        return customer.orders.stream().map(order -> order.item).sorted().toList();
    }

    @Test
    void savesAndLoadsBothSides() {
        Customer first = new Customer("a", "x", "y");
        assertEquals(2, manager.saveAll(List.of(first, new Customer("b", "z")), Customer.class));

        Customer loaded = manager.findById(first.id, Customer.class);
        assertFalse(LazyEntities.isLoaded(loaded.orders));
        assertEquals(List.of("x", "y"), items(loaded));
        assertSame(loaded, loaded.orders.getFirst().customer);

        List<Order> orders =
                manager.query(Order.class).where(eq("customer_id", first.id)).list();
        assertEquals(2, orders.size());
        assertSame(orders.get(0).customer, orders.get(1).customer);
    }

    @Test
    void updateAndDeleteCascade() {
        Customer first = new Customer("a", "x");
        manager.saveAll(List.of(first, new Customer("b", "z")), Customer.class);

        Customer loaded = manager.findById(first.id, Customer.class);
        loaded.orders.getFirst().item = "changed";
        loaded.orders.add(new Order("new", loaded));
        assertEquals(1, manager.update(loaded, Customer.class));
        assertEquals(List.of("changed", "new"), items(manager.findById(first.id, Customer.class)));

        assertEquals(1, manager.deleteById(first.id, Customer.class));
        assertEquals(1, manager.findAll(Order.class).size());
        assertEquals(1, manager.deleteAll(Customer.class));
        assertTrue(manager.findAll(Order.class).isEmpty());
    }
}
