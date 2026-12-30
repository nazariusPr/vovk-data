package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;

class FileSchemaTest {

    @Entity(name = "shops")
    public static class Shop {
        @PrimaryKey
        private Long id;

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
        private Long id;

        private int quantity;

        @ManyToOne
        private Shop shop;

        public Sale() {}

        Sale(Shop shop, int quantity) {
            this.shop = shop;
            this.quantity = quantity;
        }
    }

    @Entity(name = "products")
    public static class Product {
        @PrimaryKey
        private Long id;

        private String name;
        private int rating;
        private String note;
    }

    @Entity(name = "../outside")
    public static class Outside {
        @PrimaryKey
        private Long id;
    }

    @TempDir
    Path temp;

    private FileEntityManager<?> manager(String format, Path directory, SchemaMode mode) {
        return switch (format) {
            case "csv" -> new CsvEntityManager(directory, mode);
            case "json" -> new JsonEntityManager(directory, mode);
            default -> new XmlEntityManager(directory, mode);
        };
    }

    private FileEntityManager<?> manager(String format, Path directory) {
        return switch (format) {
            case "csv" -> new CsvEntityManager(directory);
            case "json" -> new JsonEntityManager(directory);
            default -> new XmlEntityManager(directory);
        };
    }

    private static List<String> filesIn(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void aDirectoryIsEnough(String format) throws IOException {
        Path directory = temp.resolve("not/there/yet");
        FileEntityManager<?> manager = manager(format, directory);
        Shop shop = new Shop("a");
        shop.sales.add(new Sale(shop, 3));

        assertEquals(1, manager.save(shop, Shop.class));

        assertEquals(List.of("sales." + format, "shops." + format), filesIn(directory));
        // The next start continues with the same files
        FileEntityManager<?> next = manager(format, directory);
        assertEquals(3, next.findById(shop.id, Shop.class).sales.getFirst().quantity);
        Shop second = new Shop("b");
        next.save(second, Shop.class);
        assertEquals(2L, second.id);
        assertEquals(2, manager.findAll(Shop.class).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void readingCreatesAnEmptyFile(String format) throws IOException {
        FileEntityManager<?> manager = manager(format, temp, SchemaMode.CREATE_MISSING);

        assertTrue(manager.findAll(Product.class).isEmpty());
        assertEquals(0, manager.query(Product.class).count());
        assertNull(manager.findById(1L, Product.class));
        assertEquals(0, manager.deleteAll(Product.class));

        assertEquals(List.of("products." + format), filesIn(temp));
        assertTrue(Files.size(temp.resolve("products." + format)) > 0, "the file should be valid on its own");
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void withoutPermissionNothingIsCreated(String format) throws IOException {
        FileEntityManager<?> manager = manager(format, temp, SchemaMode.NONE);

        assertThrows(RuntimeException.class, () -> manager.findAll(Product.class));
        assertThrows(RuntimeException.class, () -> manager.save(new Product(), Product.class));
        assertEquals(List.of(), filesIn(temp));
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void threadsCanShareANewFile(String format) throws Exception {
        FileEntityManager<?> manager = manager(format, temp);
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 24; i++) {
                results.add(executor.submit(() -> manager.save(new Product(), Product.class)));
            }
            for (Future<Integer> result : results) {
                assertEquals(1, result.get());
            }
        }
        assertEquals(24, manager.findAll(Product.class).size());
    }

    @Test
    void updateAddsColumnsToACsvHeaderAndKeepsTheRest() throws IOException {
        Path file = temp.resolve("products.csv");
        String content = "supplier,id,name\r\nacme,1,pen\r\n";
        Files.writeString(file, content);

        assertThrows(IllegalStateException.class, () -> manager("csv", temp, SchemaMode.CREATE_MISSING)
                .findAll(Product.class));
        assertEquals(content, Files.readString(file));

        Product product = manager("csv", temp).findAll(Product.class).getFirst();
        assertEquals("pen", product.name);
        assertEquals(0, product.rating);
        assertEquals("", product.note); // CSV cannot tell an empty text from a missing one
        assertEquals(List.of("supplier,id,name,rating,note", "acme,1,pen,0,"), Files.readAllLines(file));
    }

    @Test
    void updateDoesNotTouchACompleteCsvFile() throws IOException {
        Path file = temp.resolve("products.csv");
        String content = "id;note\n";
        Files.writeString(file, content);
        // A header without the primary key belongs to something else
        assertThrows(IllegalStateException.class, () -> manager("csv", temp).findAll(Product.class));
        assertEquals(content, Files.readString(file));

        String complete = "NOTE,id,name,rating\n\"x\",1,pen,2\n";
        Files.writeString(file, complete);
        assertEquals(2, manager("csv", temp).findAll(Product.class).getFirst().rating);
        assertEquals(complete, Files.readString(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"json", "xml"})
    void newFieldsNeedNoUpdateInJsonAndXml(String format) throws IOException {
        Path file = temp.resolve("products." + format);
        Files.writeString(
                file,
                format.equals("json")
                        ? "[{\"id\":1,\"name\":\"pen\"}]"
                        : "<rows><row><id>1</id><name>pen</name></row></rows>");
        FileEntityManager<?> manager = manager(format, temp);

        Product product = manager.findAll(Product.class).getFirst();
        assertEquals(0, product.rating);
        product.note = "new";
        assertEquals(1, manager.update(product, Product.class));

        assertEquals("new", manager(format, temp).findById(1L, Product.class).note);
    }

    @Test
    void registeredFilesComeFirstAndAreCreatedToo() throws IOException {
        CsvEntityManager manager = new CsvEntityManager(temp.resolve("data"));
        Path file = temp.resolve("custom/list.txt");
        manager.register(new CsvFileDescriptor(file, true, ';'), Product.class);

        manager.save(new Product(), Product.class);

        assertEquals(List.of("id;name;rating;note", "1;;0;"), Files.readAllLines(file));
        assertFalse(Files.exists(temp.resolve("data")));
        assertTrue(manager.unregister(Product.class));
        assertTrue(manager.findAll(Product.class).isEmpty());
        assertEquals(List.of("products.csv"), filesIn(temp.resolve("data")));
    }

    @Test
    void contentInMemoryIsNotAFileToCreate() {
        CsvEntityManager manager = new CsvEntityManager(temp);
        manager.register(new CsvFileDescriptor("id,name,rating,note\n1,pen,2,\n".getBytes(), true), Product.class);

        assertEquals("pen", manager.findAll(Product.class).getFirst().name);
    }

    @Test
    void filesStayInTheDirectory() throws IOException {
        Path directory = temp.resolve("data");
        Files.createDirectory(directory);

        assertThrows(IllegalStateException.class, () -> new CsvEntityManager(directory).findAll(Outside.class));
        assertEquals(List.of("data"), filesIn(temp));
    }
}
