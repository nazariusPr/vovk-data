package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;
import static org.nazarius.VovkDataCore.dsl.Conditions.gt;
import static org.nazarius.VovkDataCore.dsl.Conditions.in;
import static org.nazarius.VovkDataCore.dsl.Conditions.isNull;
import static org.nazarius.VovkDataCore.dsl.Conditions.lt;
import static org.nazarius.VovkDataCore.dsl.Conditions.ne;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.dsl.Sort;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortDirection;
import org.nazarius.VovkDataCore.utils.SortField;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.json.JsonFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

class FileEntityManagerTest {

    public static class Person {
        @PrimaryKey
        private Long id;

        private String name;
        private int age;
        private LocalDate born;

        public Person() {}

        Person(String name, int age) {
            this.name = name;
            this.age = age;
            this.born = LocalDate.of(2000, 1, 1);
        }
    }

    public static class Token {
        @PrimaryKey(strategy = GenerationType.UUID)
        private UUID id;

        private String label;
    }

    public static class Tag {
        @PrimaryKey(strategy = GenerationType.MANUAL)
        private String code;

        private Integer weight;

        public Tag() {}

        Tag(String code, Integer weight) {
            this.code = code;
            this.weight = weight;
        }
    }

    @TempDir
    Path directory;

    @SuppressWarnings("unchecked")
    private <T> FileEntityManager<FileDescriptor> manager(String format, Class<T> clazz) throws IOException {
        FileEntityManager<?> manager =
                switch (format) {
                    case "csv" -> new CsvEntityManager();
                    case "json" -> new JsonEntityManager();
                    default -> new XmlEntityManager();
                };

        FileEntityManager<FileDescriptor> typed = (FileEntityManager<FileDescriptor>) manager;
        typed.register(emptyFile(format, clazz.getSimpleName()), clazz);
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

    private FileEntityManager<FileDescriptor> people(String format) throws IOException {
        FileEntityManager<FileDescriptor> manager = manager(format, Person.class);
        manager.saveAll(List.of(new Person("a", 9), new Person("b", 18), new Person("c", 100)), Person.class);
        return manager;
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void queriesCompareTypedValues(String format) throws IOException {
        var manager = people(format);

        assertEquals("b", manager.query(Person.class).where(eq("age", 18)).first().name);
        assertEquals("b", manager.query(Person.class).where(eq("id", 2)).first().name);
        assertEquals(2, manager.query(Person.class).where(gt("age", 10)).count());
        assertEquals(
                2, manager.query(Person.class).where(in("age", List.of(9, 100))).count());
        assertEquals(
                3, manager.query(Person.class).where(eq("born", "2000-01-01")).count());
        assertEquals(
                List.of(9, 18, 100),
                manager.query(Person.class).sort(Sort.asc("age")).list().stream()
                        .map(p -> p.age)
                        .toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void deleteByQueryRemovesMatchingRows(String format) throws IOException {
        var manager = people(format);

        assertEquals(2, manager.query(Person.class).where(gt("age", 10)).delete());
        assertEquals(1, manager.findAll(Person.class).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void pagesQueryResults(String format) throws IOException {
        var manager = people(format);
        var byAgeDesc = List.of(new SortField("age", SortDirection.DESC));

        Page<Person> page = manager.query(Person.class).page(new Pageable(1, 2, byAgeDesc));

        assertEquals(List.of("a"), page.getElems().stream().map(p -> p.name).toList());
        assertEquals(3, page.getTotalElems());
        assertEquals(2, page.getTotalPages());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void savesUuidAndStringKeysIntoNonEmptyFiles(String format) throws IOException {
        var tokens = manager(format, Token.class);
        Token first = new Token();
        Token second = new Token();
        tokens.save(first, Token.class);
        tokens.save(second, Token.class);

        assertNotNull(second.id);
        assertNotNull(tokens.findById(second.id, Token.class));
        assertEquals(1, tokens.query(Token.class).where(eq("id", first.id)).delete());

        var tags = manager(format, Tag.class);
        tags.save(new Tag("x", 1), Tag.class);
        tags.save(new Tag("y", null), Tag.class);

        assertNull(tags.findById("y", Tag.class).weight);
        assertEquals(1, tags.deleteById("x", Tag.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void cacheHoldsOnlyStoredStateAndHandsOutCopies(String format) throws IOException {
        var manager = people(format);

        manager.findById(1L, Person.class).name = "changed without saving";
        assertEquals("a", manager.findById(1L, Person.class).name);

        Person missing = new Person("ghost", 1);
        missing.id = 99L;
        assertEquals(0, manager.update(missing, Person.class));
        assertNull(manager.findById(99L, Person.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void concurrentSavesLoseNothing(String format) throws Exception {
        var manager = manager(format, Person.class);

        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Future<Integer>> saves = IntStream.range(0, 40)
                    .mapToObj(i -> executor.submit(() -> manager.save(new Person("p" + i, i), Person.class)))
                    .toList();
            for (Future<Integer> save : saves) {
                save.get();
            }
        } finally {
            executor.shutdown();
        }

        List<Person> all = manager.findAll(Person.class);
        assertEquals(40, all.size());
        assertEquals(40, all.stream().map(p -> p.id).distinct().count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void comparisonsSkipEmptyValues(String format) throws IOException {
        var tags = manager(format, Tag.class);
        tags.saveAll(List.of(new Tag("x", 1), new Tag("y", null)), Tag.class);

        assertEquals(1, tags.query(Tag.class).where(gt("weight", 0)).count());
        assertEquals(1, tags.query(Tag.class).where(lt("weight", 5)).count());
        assertEquals(0, tags.query(Tag.class).where(ne("weight", 1)).count());
        assertEquals(0, tags.query(Tag.class).where(eq("weight", null)).count());
        assertEquals(1, tags.query(Tag.class).where(isNull("weight")).count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void readPageAppliesSort(String format) throws IOException {
        var manager = people(format);
        var byAgeDesc = List.of(new SortField("age", SortDirection.DESC));

        Page<Person> page = manager.readPage(new Pageable(0, 2, byAgeDesc), Person.class);

        assertEquals(
                List.of("c", "b"), page.getElems().stream().map(p -> p.name).toList());
        assertEquals(3, page.getTotalElems());
        assertEquals(2, page.getTotalPages());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void unregisterClearsCache(String format) throws IOException {
        var manager = people(format);
        assertNotNull(manager.findById(1L, Person.class));

        manager.unregister(Person.class);
        manager.register(emptyFile(format, "other"), Person.class);

        assertNull(manager.findById(1L, Person.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void rejectsDuplicateManualKeys(String format) throws IOException {
        var tags = manager(format, Tag.class);
        tags.save(new Tag("x", 1), Tag.class);

        assertThrows(IllegalStateException.class, () -> tags.save(new Tag("x", 2), Tag.class));
        assertThrows(
                IllegalStateException.class, () -> tags.saveAll(List.of(new Tag("y", 1), new Tag("y", 2)), Tag.class));
        assertEquals(1, tags.findAll(Tag.class).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void rejectsUnknownPageSortField(String format) throws IOException {
        var manager = people(format);
        var sort = List.of(new SortField("nope", SortDirection.ASC));

        assertThrows(IllegalArgumentException.class, () -> manager.query(Person.class)
                .page(new Pageable(0, 2, sort)));
    }
}
