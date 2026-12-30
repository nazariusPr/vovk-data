package org.nazarius.VovkORM.engine.manager;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.MapsId;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.datasource.BasicDataSource;
import org.nazarius.VovkORM.sql.builder.Select;

class JdbcSchemaTest {

    @Entity(name = "shops")
    public static class Shop {
        @PrimaryKey
        private Long id;

        @Column(nullable = false, unique = true, length = 5)
        private String name;

        @OneToMany(mappedBy = "shop", cascade = CascadeType.ALL)
        private List<Sale> sales = new ArrayList<>();

        public Shop() {}

        Shop(String name) {
            this.name = name;
        }
    }

    @Entity(name = "sales")
    public static class Sale {
        @PrimaryKey
        private int id;

        private int quantity;

        @ManyToOne(optional = false)
        private Shop shop;

        public Sale() {}

        Sale(Shop shop, int quantity) {
            this.shop = shop;
            this.quantity = quantity;
        }
    }

    public record StockId(Long shop, @Column(name = "product_code", length = 10) String product) {}

    @Entity(name = "stock")
    public static class Stock {
        @EmbeddedId
        private StockId id;

        @ManyToOne
        @MapsId("shop")
        private Shop shop;

        private int amount;

        public Stock() {}

        Stock(Shop shop, String product, int amount) {
            this.id = new StockId(null, product);
            this.shop = shop;
            this.amount = amount;
        }
    }

    // Each of these tables has a foreign key to the other one
    @Entity(name = "heads")
    public static class Head {
        @PrimaryKey
        private Long id;

        private String name;

        @OneToOne
        private Office office;
    }

    @Entity(name = "offices")
    public static class Office {
        @PrimaryKey
        private Long id;

        private String city;

        @ManyToOne
        private Head founder;

        @ManyToOne
        private Office parent;
    }

    public enum Color {
        RED,
        GREEN
    }

    @Entity(name = "samples")
    public static class Sample {
        @PrimaryKey(strategy = GenerationType.UUID)
        private UUID id;

        private String text;
        private Integer integerValue;
        private int intValue;
        private Long longObject;
        private long longValue;
        private Short shortObject;
        private short shortValue;
        private Byte byteObject;
        private byte byteValue;
        private Double doubleObject;
        private double doubleValue;
        private Float floatObject;
        private float floatValue;
        private Boolean booleanObject;
        private boolean booleanValue;
        private BigDecimal price;
        private UUID token;
        private LocalDate born;
        private LocalDateTime moment;
        private Instant instant;
        private Date changed;
        private Color color;
        private byte[] bytes;
    }

    /** What is left of an old version of the products table */
    @Entity(name = "products")
    public static class OldProduct {
        @PrimaryKey
        private Long id;

        private String name;

        public OldProduct() {}

        OldProduct(String name) {
            this.name = name;
        }
    }

    @Entity(name = "products")
    public static class Product {
        @PrimaryKey
        private Long id;

        private String name;
        private int rating;
        private boolean active;

        @Column(nullable = false)
        private String note;

        @ManyToOne
        private Shop shop;
    }

    @Entity(name = "products")
    public static class ProductWithAnotherKey {
        @PrimaryKey(strategy = GenerationType.MANUAL)
        private String code;

        private String name;
    }

    @Entity(name = "unsupported")
    public static class Unsupported {
        @PrimaryKey
        private Long id;

        private Thread thread;
    }

    @Entity(name = "text_keys")
    public static class TextKey {
        @PrimaryKey
        private String id;

        private String name;
    }

    private DataSource dataSource;

    @BeforeEach
    void createDatabase() {
        dataSource = new BasicDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
    }

    private JdbcEntityManager manager(SchemaMode mode) {
        return new JdbcEntityManager(dataSource, mode);
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Test
    void createsTheTablesOfAllRelatedEntities() throws SQLException {
        JdbcEntityManager manager = manager(SchemaMode.CREATE_MISSING);
        Shop shop = new Shop("a");
        shop.sales.add(new Sale(shop, 3));

        assertEquals(1, manager.save(shop, Shop.class));
        manager.save(new Stock(shop, "pen", 7), Stock.class);

        Shop found = manager.query(Shop.class).where(eq("name", "a")).first();
        assertEquals(3, found.sales.getFirst().quantity);
        assertEquals(7, manager.findById(new StockId(shop.id, "pen"), Stock.class).amount);

        assertThrows(SQLException.class, () -> execute("INSERT INTO sales (quantity, shop_id) VALUES (1, 999)"));
        assertThrows(SQLException.class, () -> execute("INSERT INTO sales (quantity) VALUES (1)"));
        assertThrows(
                SQLException.class,
                () -> execute("INSERT INTO stock (shop, product_code, amount) VALUES (999, 'pen', 1)"));
        assertThrows(DataAccessException.class, () -> manager.save(new Stock(shop, "pen", 8), Stock.class));
    }

    @Test
    void readingCreatesAnEmptyTable() {
        JdbcEntityManager manager = manager(SchemaMode.UPDATE);

        assertTrue(manager.findAll(Shop.class).isEmpty());
        assertEquals(0, manager.query(Sale.class).count());
        assertNull(manager.findById(new StockId(1L, "pen"), Stock.class));
        assertEquals(0, manager.deleteAll(Stock.class));
    }

    @Test
    void columnsFollowTheAnnotations() {
        JdbcEntityManager manager = manager(SchemaMode.CREATE_MISSING);
        manager.save(new Shop("a"), Shop.class);

        assertThrows(DataAccessException.class, () -> manager.save(new Shop("a"), Shop.class));
        assertThrows(DataAccessException.class, () -> manager.save(new Shop(null), Shop.class));
        assertThrows(DataAccessException.class, () -> manager.save(new Shop("longer"), Shop.class));
        assertEquals(1, manager.findAll(Shop.class).size());
    }

    @Test
    void createsTablesThatReferToEachOther() {
        JdbcEntityManager manager = manager(SchemaMode.CREATE_MISSING);
        Office office = new Office();
        office.city = "Lviv";
        manager.save(office, Office.class);
        Head head = new Head();
        head.name = "ann";
        head.office = office;
        manager.save(head, Head.class);
        office.founder = head;
        office.parent = office;
        manager.update(office, Office.class);

        assertEquals("Lviv", manager.findById(head.id, Head.class).office.city);
        for (String sql : List.of(
                "INSERT INTO heads (office_id) VALUES (999)",
                "INSERT INTO offices (founder_id) VALUES (999)",
                "INSERT INTO offices (parent_id) VALUES (999)")) {
            assertThrows(SQLException.class, () -> execute(sql), sql);
        }
    }

    @Test
    void everySupportedTypeIsReadBack() {
        JdbcEntityManager manager = manager(SchemaMode.CREATE_MISSING);
        Sample sample = new Sample();
        sample.text = "it's";
        sample.integerValue = Integer.MIN_VALUE;
        sample.intValue = Integer.MAX_VALUE;
        sample.longObject = Long.MIN_VALUE;
        sample.longValue = Long.MAX_VALUE;
        sample.shortObject = Short.MIN_VALUE;
        sample.shortValue = Short.MAX_VALUE;
        sample.byteObject = Byte.MIN_VALUE;
        sample.byteValue = Byte.MAX_VALUE;
        sample.doubleObject = 0.1;
        sample.doubleValue = -1.0e100;
        sample.floatObject = 0.1f;
        sample.floatValue = -1.5f;
        sample.booleanObject = true;
        sample.booleanValue = true;
        sample.price = new BigDecimal("12345678901234.56789");
        sample.token = UUID.randomUUID();
        sample.born = LocalDate.of(2024, 2, 29);
        sample.moment = LocalDateTime.of(2024, 2, 29, 23, 59, 58, 123_000_000);
        sample.instant = Instant.parse("2024-07-01T12:30:15.5Z");
        sample.changed = new Date(1_700_000_000_123L);
        sample.color = Color.GREEN;
        sample.bytes = new byte[] {0, 1, -1};
        manager.save(sample, Sample.class);

        Sample found = manager.findAll(Sample.class).getFirst();

        assertEquals(sample.id, found.id);
        assertEquals(sample.text, found.text);
        assertEquals(sample.integerValue, found.integerValue);
        assertEquals(sample.intValue, found.intValue);
        assertEquals(sample.longObject, found.longObject);
        assertEquals(sample.longValue, found.longValue);
        assertEquals(sample.shortObject, found.shortObject);
        assertEquals(sample.shortValue, found.shortValue);
        assertEquals(sample.byteObject, found.byteObject);
        assertEquals(sample.byteValue, found.byteValue);
        assertEquals(sample.doubleObject, found.doubleObject);
        assertEquals(sample.doubleValue, found.doubleValue);
        assertEquals(sample.floatObject, found.floatObject);
        assertEquals(sample.floatValue, found.floatValue);
        assertEquals(sample.booleanObject, found.booleanObject);
        assertTrue(found.booleanValue);
        assertEquals(sample.price, found.price);
        assertEquals(sample.token, found.token);
        assertEquals(sample.born, found.born);
        assertEquals(sample.moment, found.moment);
        assertEquals(sample.instant, found.instant);
        assertEquals(sample.changed.getTime(), found.changed.getTime());
        assertEquals(sample.color, found.color);
        assertArrayEquals(sample.bytes, found.bytes);

        // Objects may be missing, primitives keep their defaults
        Sample empty = new Sample();
        manager.save(empty, Sample.class);
        Sample foundEmpty =
                manager.query(Sample.class).where(eq("id", empty.id)).first();
        assertNull(foundEmpty.price);
        assertNull(foundEmpty.instant);
        assertEquals(0, foundEmpty.intValue);
        assertFalse(foundEmpty.booleanValue);
    }

    @Test
    void updateAddsMissingColumnsAndKeepsRows() {
        manager(SchemaMode.CREATE_MISSING).save(new OldProduct("pen"), OldProduct.class);

        JdbcEntityManager manager = manager(SchemaMode.UPDATE);
        Product old = manager.findAll(Product.class).getFirst();
        assertEquals("pen", old.name);
        assertEquals(0, old.rating);
        assertFalse(old.active);
        assertNull(old.note);
        assertNull(old.shop);

        old.shop = new Shop("a");
        old.rating = 5;
        old.active = true;
        manager.save(old.shop, Shop.class);
        assertEquals(1, manager.update(old, Product.class));

        // The next start has nothing left to do
        Product found = manager(SchemaMode.UPDATE).findById(old.id, Product.class);
        assertEquals(5, found.rating);
        assertEquals("a", found.shop.name);
        assertThrows(SQLException.class, () -> execute("INSERT INTO products (shop_id) VALUES (999)"));
        assertEquals(1, manager(SchemaMode.UPDATE).findAll(OldProduct.class).size());
    }

    @Test
    void otherModesLeaveExistingTablesAlone() {
        manager(SchemaMode.CREATE_MISSING).save(new OldProduct("pen"), OldProduct.class);

        assertThrows(DataAccessException.class, () -> manager(SchemaMode.CREATE_MISSING)
                .findAll(Product.class));
        assertThrows(DataAccessException.class, () -> manager(SchemaMode.NONE).findAll(Product.class));
        assertThrows(DataAccessException.class, () -> new JdbcEntityManager(dataSource).findAll(Sample.class));
        assertEquals(1, manager(SchemaMode.NONE).findAll(OldProduct.class).size());
    }

    @Test
    void registerPreparesTablesForStatementsWithoutAnEntityClass() {
        JdbcEntityManager manager = manager(SchemaMode.CREATE_MISSING);
        Select select = Select.select("id").from("sales");
        assertThrows(DataAccessException.class, () -> manager.fetchStore(select));

        manager.register(Shop.class, Sample.class);

        assertTrue(manager.fetchStore(select).isEmpty());
        assertTrue(manager.fetchStore(Select.select("id").from("samples")).isEmpty());
    }

    @Test
    void rejectsWhatCannotBeCreated() {
        JdbcEntityManager manager = manager(SchemaMode.UPDATE);

        String type = assertThrows(IllegalStateException.class, () -> manager.findAll(Unsupported.class))
                .getMessage();
        assertTrue(type.contains("Unsupported.thread"), type);
        String key = assertThrows(IllegalStateException.class, () -> manager.findAll(TextKey.class))
                .getMessage();
        assertTrue(key.contains("GenerationType.UUID"), key);

        manager.save(new OldProduct("pen"), OldProduct.class);
        String missingKey = assertThrows(
                        IllegalStateException.class, () -> manager.findAll(ProductWithAnotherKey.class))
                .getMessage();
        assertTrue(missingKey.contains("code"), missingKey);
        assertEquals(1, manager.findAll(OldProduct.class).size());
    }

    @Test
    void neverHoldsTwoConnections() {
        AtomicInteger open = new AtomicInteger();
        DataSource single = proxy(DataSource.class, dataSource, (name, result) -> {
            if (!name.equals("getConnection")) {
                return result;
            }
            assertEquals(1, open.incrementAndGet(), "a pool with one connection would be exhausted");
            return proxy(Connection.class, result, (method, value) -> {
                if (method.equals("close")) {
                    open.decrementAndGet();
                }
                return value;
            });
        });
        JdbcEntityManager manager = new JdbcEntityManager(single, SchemaMode.UPDATE);

        Shop shop = new Shop("a");
        shop.sales.add(new Sale(shop, 3));
        manager.save(shop, Shop.class);
        manager.save(new Stock(shop, "pen", 1), Stock.class);

        assertEquals(1, manager.deleteById(new StockId(shop.id, "pen"), Stock.class));
        assertEquals(1, manager.delete(shop, Shop.class));
        assertEquals(0, open.get());
    }

    @Test
    void severalApplicationsCanStartAtOnce() throws Exception {
        int count = 8;
        try (ExecutorService executor = Executors.newFixedThreadPool(count)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String name = "s" + i;
                results.add(executor.submit(() -> manager(SchemaMode.UPDATE).save(new Shop(name), Shop.class)));
            }
            for (Future<Integer> result : results) {
                assertEquals(1, result.get());
            }
        }
        assertEquals(count, manager(SchemaMode.NONE).findAll(Shop.class).size());
    }

    private interface ResultHandler {
        Object handle(String method, Object result);
    }

    private static <T> T proxy(Class<T> type, Object target, ResultHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
            try {
                return handler.handle(method.getName(), method.invoke(target, args));
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }
}
