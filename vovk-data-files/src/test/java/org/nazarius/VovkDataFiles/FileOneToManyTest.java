package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.json.JsonFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

class FileOneToManyTest {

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

    @TempDir
    Path directory;

    @SuppressWarnings("unchecked")
    private FileEntityManager<FileDescriptor> manager(String format) throws IOException {
        FileEntityManager<?> manager =
                switch (format) {
                    case "csv" -> new CsvEntityManager();
                    case "json" -> new JsonEntityManager();
                    default -> new XmlEntityManager();
                };

        FileEntityManager<FileDescriptor> typed = (FileEntityManager<FileDescriptor>) manager;
        typed.register(emptyFile(format, "customers"), Customer.class);
        typed.register(emptyFile(format, "orders"), Order.class);
        return typed;
    }

    private FileDescriptor emptyFile(String format, String name) throws IOException {
        Path file = directory.resolve(name + "." + format);

        return switch (format) {
            case "csv" -> {
                Files.writeString(file, "");
                yield new CsvFileDescriptor(file, true);
            }
            case "json" -> {
                Files.writeString(file, "[]");
                yield new JsonFileDescriptor(file);
            }
            default -> {
                Files.writeString(file, "<rows/>");
                yield new XmlFileDescriptor(file);
            }
        };
    }

    private static List<String> items(Customer customer) {
        return customer.orders.stream().map(order -> order.item).sorted().toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void savesAndLoadsBothSides(String format) throws IOException {
        var manager = manager(format);
        Customer first = new Customer("a", "x", "y");
        assertEquals(2, manager.saveAll(List.of(first, new Customer("b", "z")), Customer.class));

        Customer loaded = manager.findById(first.id, Customer.class);
        assertFalse(LazyEntities.isLoaded(loaded.orders));
        assertEquals(List.of("x", "y"), items(loaded));
        assertSame(loaded, loaded.orders.getFirst().customer);

        List<Order> orders =
                manager.query(Order.class).where(eq("customer_id", first.id)).list();
        assertEquals(2, orders.size());
        assertEquals("a", orders.getFirst().customer.name);
        assertSame(orders.get(0).customer, orders.get(1).customer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void updateAndDeleteCascade(String format) throws IOException {
        var manager = manager(format);
        Customer first = new Customer("a", "x");
        Customer second = new Customer("b", "z");
        manager.saveAll(List.of(first, second), Customer.class);

        Customer loaded = manager.findById(first.id, Customer.class);
        loaded.orders.getFirst().item = "changed";
        loaded.orders.add(new Order("new", loaded));
        assertEquals(1, manager.update(loaded, Customer.class));
        assertEquals(List.of("changed", "new"), items(manager.findById(first.id, Customer.class)));
        assertEquals(List.of("z"), items(manager.findById(second.id, Customer.class)));

        assertEquals(1, manager.deleteById(first.id, Customer.class));
        assertEquals(1, manager.findAll(Order.class).size());
        assertEquals(1, manager.query(Customer.class).where(eq("name", "b")).delete());
        assertTrue(manager.findAll(Order.class).isEmpty());
    }
}
