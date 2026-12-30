package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.MapsId;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.json.JsonFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

class FileCompositeKeyTest {

    public static class Purchase {
        @PrimaryKey
        private Long id;

        private String number;

        @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL)
        private List<Item> items = new ArrayList<>();
    }

    public record ItemId(@Column(name = "purchase_id") Long purchaseId, int position) {}

    public static class Item {
        @EmbeddedId
        private ItemId id;

        private String name;

        @ManyToOne
        @MapsId("purchaseId")
        private Purchase purchase;

        public Item() {}

        Item(Purchase purchase, int position, String name) {
            this.id = new ItemId(null, position);
            this.purchase = purchase;
            this.name = name;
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
        typed.register(emptyFile(format, "purchases"), Purchase.class);
        typed.register(emptyFile(format, "items"), Item.class);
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

    private Purchase savedPurchase(FileEntityManager<FileDescriptor> manager) {
        Purchase purchase = new Purchase();
        purchase.items.add(new Item(purchase, 1, "a"));
        purchase.items.add(new Item(purchase, 2, "b"));
        assertEquals(1, manager.save(purchase, Purchase.class));
        return purchase;
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void findsUpdatesAndDeletesByKey(String format) throws IOException {
        var manager = manager(format);
        Long first = savedPurchase(manager).id;
        Long second = savedPurchase(manager).id;

        Item item = manager.findById(new ItemId(first, 2), Item.class);
        assertEquals("b", item.name);
        assertEquals(first, item.purchase.id);
        assertNull(manager.findById(new ItemId(first, 3), Item.class));

        item.name = "changed";
        assertEquals(1, manager.update(item, Item.class));
        assertEquals("changed", manager.findById(new ItemId(first, 2), Item.class).name);
        assertEquals("b", manager.findById(new ItemId(second, 2), Item.class).name);

        assertEquals(1, manager.deleteById(new ItemId(first, 1), Item.class));
        assertEquals(1, manager.query(Item.class).where(eq("position", 1)).delete());
        assertEquals(2, manager.findAll(Item.class).size());

        assertThrows(IllegalStateException.class, () -> manager.save(item, Item.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void cascadesFromTheParent(String format) throws IOException {
        var manager = manager(format);
        Purchase saved = savedPurchase(manager);
        savedPurchase(manager);

        Purchase loaded = manager.findById(saved.id, Purchase.class);
        assertEquals(2, loaded.items.size());
        loaded.items.add(new Item(loaded, 3, "c"));
        manager.update(loaded, Purchase.class);
        assertEquals("c", manager.findById(new ItemId(saved.id, 3), Item.class).name);

        manager.deleteById(saved.id, Purchase.class);
        assertEquals(2, manager.findAll(Item.class).size());
    }

    @Test
    void csvHeaderMustContainTheWholeKey() throws IOException {
        Path file = directory.resolve("partial.csv");
        Files.writeString(file, "purchase_id,name\n1,a\n");
        CsvEntityManager manager = new CsvEntityManager();
        manager.register(new CsvFileDescriptor(file, true), Item.class);

        RuntimeException error = assertThrows(RuntimeException.class, () -> manager.findAll(Item.class));
        assertTrue(error.getMessage().contains("position"));
    }
}
