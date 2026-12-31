package org.nazarius.VovkORM.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.api.CopyResult;
import org.nazarius.VovkDataCore.api.DataTransfer;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.enums.ConflictMode;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataInMemory.engine.manager.DefaultInMemoryEntityManager;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.datasource.BasicDataSource;

class DataTransferTest {

    enum Kind {
        JDBC,
        CSV,
        JSON,
        XML,
        MEMORY
    }

    enum Level {
        JUNIOR,
        SENIOR
    }

    @Entity(name = "cities")
    public static class City {
        @PrimaryKey
        private Long id;

        private String name;

        public City() {}

        City(String name) {
            this.name = name;
        }
    }

    @Entity(name = "workers")
    public static class Worker {
        @PrimaryKey
        private Long id;

        @Validate(notBlank = true)
        private String name;

        private BigDecimal salary;
        private LocalDate born;
        private Instant hired;
        private Level level;
        private boolean active;
        private int age;

        @ManyToOne
        private City city;

        @ManyToOne
        private Worker boss;

        public Worker() {}

        Worker(String name, City city) {
            this.name = name;
            this.city = city;
        }
    }

    @Entity(name = "tokens")
    public static class Token {
        @PrimaryKey(strategy = GenerationType.UUID)
        private UUID id;

        private String text;
    }

    public record SeatId(Integer hall, Integer number) {}

    @Entity(name = "seats")
    public static class Seat {
        @EmbeddedId
        private SeatId id;

        private String owner;

        public Seat() {}

        Seat(int hall, int number, String owner) {
            this.id = new SeatId(hall, number);
            this.owner = owner;
        }
    }

    @Entity(name = "photos")
    public static class Photo {
        @PrimaryKey
        private Long id;

        private byte[] content;
    }

    @TempDir
    Path directory;

    static Stream<Arguments> pairs() {
        return Stream.of(Kind.values())
                .flatMap(source -> Stream.of(Kind.values()).map(target -> Arguments.of(source, target)));
    }

    @ParameterizedTest
    @MethodSource("pairs")
    void copiesBetweenAllDataSources(Kind from, Kind to) {
        EntityManager source = create(from);
        EntityManager target = create(to);

        City removed = new City("Removed");
        City lviv = new City("Lviv");
        source.saveAll(List.of(removed, lviv), City.class);
        source.delete(removed, City.class);

        // The worker has a smaller key than the boss it refers to
        Worker worker = new Worker("Ann", lviv);
        worker.salary = new BigDecimal("1234.56");
        worker.born = LocalDate.of(1990, 2, 28);
        worker.hired = Instant.parse("2020-05-06T07:08:09Z");
        worker.level = Level.SENIOR;
        worker.active = true;
        worker.age = 36;
        Worker boss = new Worker("Bob, \"the\" boss", null);
        source.saveAll(List.of(worker, boss), Worker.class);
        worker.boss = boss;
        source.update(worker, Worker.class);

        Token token = new Token();
        token.text = "secret";
        source.save(token, Token.class);
        source.saveAll(List.of(new Seat(1, 1, "Ann"), new Seat(1, 2, "Bob")), Seat.class);

        CopyResult result =
                DataTransfer.from(source).to(target).copy(Worker.class, City.class, Token.class, Seat.class);

        assertEquals(new CopyResult(6, 0, 0), result);
        Worker copy = target.findById(worker.id, Worker.class);
        assertEquals("Ann", copy.name);
        assertEquals(0, new BigDecimal("1234.56").compareTo(copy.salary));
        assertEquals(worker.born, copy.born);
        assertEquals(worker.hired, copy.hired);
        assertEquals(Level.SENIOR, copy.level);
        assertTrue(copy.active);
        assertEquals(36, copy.age);
        assertEquals(lviv.id, copy.city.id);
        assertEquals("Lviv", copy.city.name);
        assertEquals("Bob, \"the\" boss", copy.boss.name);
        assertNull(copy.boss.city);
        assertNull(copy.boss.salary);
        assertEquals("secret", target.findById(token.id, Token.class).text);
        assertEquals("Bob", target.findById(new SeatId(1, 2), Seat.class).owner);

        // The next generated key must not be one of the copied ones
        City next = new City("Kyiv");
        target.save(next, City.class);
        assertTrue(next.id > lviv.id, "key " + next.id);
        assertEquals(2, target.query(City.class).count());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aConflictCopiesNothingByDefault(Kind to) {
        EntityManager source = createMemory();
        source.saveAll(List.of(new City("Lviv"), new City("Kyiv")), City.class);
        source.save(new Worker("Ann", null), Worker.class);
        EntityManager target = create(to);
        Worker existing = new Worker("Existing", null);
        target.save(existing, Worker.class);

        IllegalStateException e = assertThrows(
                IllegalStateException.class,
                () -> DataTransfer.from(source).to(target).copy(City.class, Worker.class));

        assertTrue(e.getMessage().contains("1 of 1 Worker"), e.getMessage());
        assertEquals(0, target.query(City.class).count());
        assertEquals("Existing", target.findById(existing.id, Worker.class).name);
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void existingEntitiesAreSkippedOrReplaced(Kind to) {
        EntityManager source = createMemory();
        source.saveAll(List.of(new City("New 1"), new City("New 2")), City.class);
        source.saveAll(List.of(new Seat(1, 1, "New"), new Seat(1, 2, "New")), Seat.class);
        EntityManager target = create(to);
        City old = new City("Old");
        target.save(old, City.class);
        target.save(new Seat(1, 1, "Old"), Seat.class);
        // Cached now, and must not be served after it is replaced
        assertEquals("Old", target.findById(old.id, City.class).name);
        DataTransfer transfer = DataTransfer.from(source).to(target);

        assertEquals(
                new CopyResult(2, 0, 2), transfer.onConflict(ConflictMode.SKIP).copy(City.class, Seat.class));
        assertEquals("Old", target.findById(old.id, City.class).name);
        assertEquals("Old", target.findById(new SeatId(1, 1), Seat.class).owner);

        assertEquals(
                new CopyResult(0, 4, 0),
                transfer.onConflict(ConflictMode.REPLACE).copy(City.class, Seat.class));
        assertEquals("New 1", target.findById(old.id, City.class).name);
        assertEquals("New", target.findById(new SeatId(1, 1), Seat.class).owner);
        assertEquals(2, target.query(City.class).count());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void takesPartInAnActiveTransaction(Kind to) {
        EntityManager source = createMemory();
        source.save(new City("Lviv"), City.class);
        EntityManager target = create(to);
        target.save(new City("Existing"), City.class);
        target.deleteAll(City.class);

        try (Transaction transaction = target.beginTransaction()) {
            DataTransfer.from(source).to(target).copy(City.class);
            assertEquals(1, target.query(City.class).count());
            transaction.rollback();
        }

        assertEquals(0, target.query(City.class).count());
    }

    @Test
    void validatesUnlessToldOtherwise() {
        EntityManager source = createMemory();
        source.importRows(List.of(worker(7L, " ")), Worker.class, ConflictMode.FAIL);
        EntityManager target = createDatabase();
        DataTransfer transfer = DataTransfer.from(source).to(target);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> transfer.copy(Worker.class));
        assertTrue(e.getMessage().contains("Worker 7") && e.getMessage().contains("name"), e.getMessage());
        assertEquals(0, target.query(Worker.class).count());

        assertEquals(1, transfer.withoutValidation().copy(Worker.class).inserted());
        assertNotNull(target.findById(7L, Worker.class));
    }

    @Test
    void generatedKeysAreNeverMovedBackwards() {
        EntityManager target = createDatabase();
        List<City> cities = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            cities.add(new City("City " + i));
        }
        target.saveAll(cities, City.class);
        target.deleteAll(City.class);
        EntityManager source = createMemory();
        source.save(new City("Lviv"), City.class);

        DataTransfer.from(source).to(target).copy(City.class);

        City next = new City("Kyiv");
        target.save(next, City.class);
        assertEquals(11L, next.id);
    }

    @Test
    void copiesMoreRowsThanFitInOneBatch() {
        EntityManager source = createMemory();
        List<City> cities = new ArrayList<>();
        for (int i = 0; i < 1234; i++) {
            cities.add(new City(i % 100 == 0 ? null : "City " + i));
        }
        source.saveAll(cities, City.class);
        EntityManager target = createDatabase();
        DataTransfer transfer = DataTransfer.from(source).to(target);

        assertEquals(1234, transfer.copy(City.class).inserted());
        assertEquals(
                1234, transfer.onConflict(ConflictMode.REPLACE).copy(City.class).replaced());
        assertEquals("City 1233", target.findById(1234L, City.class).name);
    }

    @Test
    void aMissingRelatedEntityIsRejectedByTheDatabase() {
        EntityManager source = createMemory();
        City city = new City("Lviv");
        source.save(city, City.class);
        source.save(new Worker("Ann", city), Worker.class);
        EntityManager target = createDatabase();

        assertThrows(
                DataAccessException.class,
                () -> DataTransfer.from(source).to(target).copy(Worker.class));
        assertEquals(0, target.query(Worker.class).count());
    }

    @ParameterizedTest
    @EnumSource(names = {"CSV", "JSON", "XML"})
    void valuesThatAFileCannotKeepAreRejected(Kind to) {
        EntityManager source = createDatabase();
        Photo photo = new Photo();
        photo.content = new byte[] {1, 2, 3};
        source.save(photo, Photo.class);
        EntityManager target = create(to);

        IllegalStateException e = assertThrows(
                IllegalStateException.class,
                () -> DataTransfer.from(source).to(target).copy(Photo.class));

        assertTrue(e.getMessage().contains("content of Photo 1"), e.getMessage());
        assertEquals(0, target.query(Photo.class).count());
    }

    @Test
    void repeatedAndMissingKeysAreRejected() throws IOException {
        Path file = Files.createDirectories(directory.resolve("broken")).resolve("cities.csv");
        EntityManager source = new CsvEntityManager(file.getParent());
        EntityManager target = createMemory();
        DataTransfer transfer = DataTransfer.from(source).to(target);

        Files.writeString(file, "id,name\n5,Lviv\n5,Kyiv\n");
        assertTrue(assertThrows(IllegalStateException.class, () -> transfer.copy(City.class))
                .getMessage()
                .contains("City 5"));

        Files.writeString(file, "id,name\n,Lviv\n");
        assertTrue(assertThrows(IllegalStateException.class, () -> transfer.copy(City.class))
                .getMessage()
                .contains("without a primary key"));
        assertEquals(0, target.query(City.class).count());
    }

    @Test
    void importedRowsAreConverted() {
        EntityManager target = createDatabase();
        Row row = worker(3L, "Ann").put("age", "36").put("salary", 10);

        target.importRows(List.of(row), Worker.class, ConflictMode.FAIL);
        assertEquals(36, target.findById(3L, Worker.class).age);

        Row broken = worker(4L, "Bob").put("age", "many");
        IllegalStateException e = assertThrows(
                IllegalStateException.class, () -> target.importRows(List.of(broken), Worker.class, ConflictMode.FAIL));
        assertTrue(e.getMessage().contains("age of Worker 4"), e.getMessage());
    }

    @Test
    void anEmptySourceIsFine() {
        assertEquals(
                new CopyResult(0, 0, 0),
                DataTransfer.from(createMemory()).to(createDatabase()).copy(City.class));
    }

    @Test
    void rejectsUselessTransfers() {
        EntityManager manager = createMemory();
        assertThrows(
                IllegalArgumentException.class, () -> DataTransfer.from(manager).to(manager));
        DataTransfer transfer = DataTransfer.from(manager).to(createMemory());
        assertThrows(IllegalArgumentException.class, transfer::copy);
    }

    private static Row worker(Long id, String name) {
        return new DataRow(id, new LinkedHashMap<>()).put("id", id).put("name", name);
    }

    private EntityManager create(Kind kind) {
        Path files = directory.resolve(UUID.randomUUID().toString());
        return switch (kind) {
            case JDBC -> createDatabase();
            case CSV -> new CsvEntityManager(files);
            case JSON -> new JsonEntityManager(files);
            case XML -> new XmlEntityManager(files);
            case MEMORY -> createMemory();
        };
    }

    private static EntityManager createMemory() {
        return new DefaultInMemoryEntityManager(new InMemoryStorage(), SchemaMode.UPDATE);
    }

    private static EntityManager createDatabase() {
        DataSource dataSource =
                new BasicDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        // Fails early if the database is not available
        try (Connection ignored = dataSource.getConnection()) {
            return new JdbcEntityManager(dataSource, SchemaMode.UPDATE);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
