package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

/** Cases that depend on what an existing file looks like */
class FileFormatTest {

    public static class Item {
        @PrimaryKey
        private Long id;

        private String name;
        private int qty;
    }

    @TempDir
    Path directory;

    private Path file(String name, String content) throws IOException {
        return Files.writeString(directory.resolve(name), content);
    }

    private CsvEntityManager csv(Path path) {
        CsvEntityManager manager = new CsvEntityManager();
        manager.register(new CsvFileDescriptor(path, true), Item.class);
        return manager;
    }

    private XmlEntityManager xml(Path path) {
        XmlEntityManager manager = new XmlEntityManager();
        manager.register(new XmlFileDescriptor(path), Item.class);
        return manager;
    }

    private static Item item(String name) {
        Item item = new Item();
        item.name = name;
        return item;
    }

    @Test
    void csvColumnsAreMatchedByHeaderAndUnknownOnesKept() throws IOException {
        Path path = file("a.csv", "\uFEFFQty,note,ID,name\r\n5,keep me,1,a\r\n6,and me,2,b\r\n");
        CsvEntityManager manager = csv(path);

        Item first = manager.findById(1L, Item.class);
        assertEquals("a", first.name);
        assertEquals(5, first.qty);

        first.name = "renamed";
        manager.update(first, Item.class);
        manager.save(item("c"), Item.class);
        manager.deleteById(2L, Item.class);

        assertEquals(List.of("Qty,note,ID,name", "5,keep me,1,renamed", "0,,3,c"), Files.readAllLines(path));
    }

    @Test
    void csvColumnMissingFromHeaderIsAdded() throws IOException {
        Path path = file("b.csv", "id,name\r\n1,a\r\n");
        CsvEntityManager manager = csv(path);

        assertEquals(0, manager.findById(1L, Item.class).qty);
        manager.save(item("b"), Item.class);

        assertEquals(List.of("id,name,qty", "1,a,0", "2,b,0"), Files.readAllLines(path));
    }

    @Test
    void csvHeaderThatDoesNotFitTheEntityIsRejected() throws IOException {
        Path renamed = file("c.csv", "id,title,qty\r\n1,a,2\r\n");
        Path noKey = file("d.csv", "name,qty\r\na,2\r\n");

        assertThrows(IllegalStateException.class, () -> csv(renamed).findAll(Item.class));
        assertThrows(IllegalStateException.class, () -> csv(noKey).findAll(Item.class));
    }

    @Test
    void xmlEmptyFileAndMissingElementsAreRead() throws IOException {
        assertEquals(List.of(), xml(file("e.xml", "")).findAll(Item.class));

        Item loaded = xml(file("f.xml", "<rows><row><id>1</id></row></rows>")).findById(1L, Item.class);
        assertNull(loaded.name);
        assertEquals(0, loaded.qty);
    }

    @Test
    void xmlAttributesOnValuesAreNotMistakenForTheValue() throws IOException {
        Path path = file("g.xml", "<rows><row><id>1</id><name lang=\"en\">a</name></row></rows>");

        assertEquals("a", xml(path).findById(1L, Item.class).name);
    }

    @Test
    void xmlRepeatedOrNestedElementsAreRejected() throws IOException {
        Path repeated = file("h.xml", "<rows><row><id>1</id><name>a</name><name>b</name></row></rows>");
        Path nested = file("i.xml", "<rows><row><id>1</id><name><first>a</first></name></row></rows>");

        assertThrows(IllegalStateException.class, () -> xml(repeated).findAll(Item.class));
        assertThrows(IllegalStateException.class, () -> xml(nested).findAll(Item.class));
    }

    @Test
    void xmlKeepsNullApartFromEmptyString() throws IOException {
        XmlEntityManager manager = xml(file("j.xml", "<rows/>"));
        manager.saveAll(List.of(item(null), item("")), Item.class);

        assertNull(manager.findById(1L, Item.class).name);
        assertEquals("", manager.findById(2L, Item.class).name);
    }

    @Test
    void failedWriteLeavesNoTempFile() throws IOException {
        XmlEntityManager manager = xml(file("k.xml", "<rows/>"));

        assertThrows(RuntimeException.class, () -> manager.save(item("\u0001"), Item.class));

        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
        assertEquals("<rows/>", Files.readString(directory.resolve("k.xml")));
    }
}
