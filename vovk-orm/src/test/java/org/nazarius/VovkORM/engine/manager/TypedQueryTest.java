package org.nazarius.VovkORM.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Aggregates.avg;
import static org.nazarius.VovkDataCore.dsl.Aggregates.count;
import static org.nazarius.VovkDataCore.dsl.Aggregates.max;
import static org.nazarius.VovkDataCore.dsl.Aggregates.min;
import static org.nazarius.VovkDataCore.dsl.Aggregates.sum;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;
import static org.nazarius.VovkDataCore.dsl.Conditions.gt;
import static org.nazarius.VovkDataCore.dsl.Conditions.gte;
import static org.nazarius.VovkDataCore.dsl.Conditions.in;
import static org.nazarius.VovkDataCore.dsl.Conditions.isNotNull;
import static org.nazarius.VovkDataCore.dsl.Conditions.isNull;
import static org.nazarius.VovkDataCore.dsl.Conditions.like;
import static org.nazarius.VovkDataCore.dsl.Conditions.lt;
import static org.nazarius.VovkDataCore.dsl.Conditions.lte;
import static org.nazarius.VovkDataCore.dsl.Conditions.ne;
import static org.nazarius.VovkDataCore.dsl.Conditions.or;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.dsl.Condition;
import org.nazarius.VovkDataCore.dsl.Group;
import org.nazarius.VovkDataCore.dsl.Sort;
import org.nazarius.VovkORM.engine.manager.TestManagers.Kind;

/** References to getters and aggregates, with the same results in every data source */
class TypedQueryTest {

    enum Level {
        SENIOR,
        JUNIOR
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

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    public static class Person {
        @PrimaryKey
        private Long id;

        // The column has another name than the field
        @Column(name = "full_name")
        private String name;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    @Entity(name = "workers")
    public static class Worker extends Person {
        private int age;
        private BigDecimal salary;
        private Double rating;
        private LocalDate born;
        private Level level;
        private boolean active;
        private UUID token;

        @ManyToOne
        private City city;

        public Worker() {}

        Worker(String name, int age, String salary, City city) {
            super.name = name;
            this.age = age;
            this.salary = salary == null ? null : new BigDecimal(salary);
            this.city = city;
        }

        public int getAge() {
            return age;
        }

        public BigDecimal getSalary() {
            return salary;
        }

        public Double getRating() {
            return rating;
        }

        // Named like a record component
        public LocalDate born() {
            return born;
        }

        public Level getLevel() {
            return level;
        }

        public boolean isActive() {
            return active;
        }

        public UUID getToken() {
            return token;
        }

        public City getCity() {
            return city;
        }

        public String getNickname() {
            return "none";
        }
    }

    public record SeatId(Integer hall, Integer number) {}

    @Entity(name = "seats")
    public static class Seat {
        @EmbeddedId
        private SeatId id;

        private String owner;

        public SeatId getId() {
            return id;
        }
    }

    @TempDir
    Path directory;

    private final City lviv = new City("Lviv");
    private final City kyiv = new City("Kyiv");

    private EntityManager create(Kind kind) {
        EntityManager manager = TestManagers.create(kind, directory);
        manager.saveAll(List.of(lviv, kyiv), City.class);

        Worker ann = new Worker("Ann", 30, "100.50", lviv);
        ann.rating = 4.5;
        ann.born = LocalDate.of(1990, 1, 2);
        ann.level = Level.SENIOR;
        ann.active = true;
        Worker bob = new Worker("Bob", 20, "200.25", lviv);
        bob.rating = 3.5;
        bob.born = LocalDate.of(2000, 1, 2);
        bob.level = Level.JUNIOR;
        Worker eve = new Worker("Eve", 41, null, kyiv);
        eve.active = true;
        Worker dan = new Worker("Dan", 50, "10", null);
        manager.saveAll(List.of(ann, bob, eve, dan), Worker.class);
        return manager;
    }

    private static List<String> names(EntityManager manager, Condition condition) {
        return manager.query(Worker.class).where(condition).sort(Sort.asc(Worker::getName)).list().stream()
                .map(Worker::getName)
                .toList();
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void fieldsAreGivenAsGetters(Kind kind) {
        EntityManager manager = create(kind);

        assertEquals(List.of("Dan", "Eve"), names(manager, gt(Worker::getAge, 30)));
        assertEquals(List.of("Ann", "Dan", "Eve"), names(manager, gte(Worker::getAge, 30)));
        assertEquals(List.of("Bob"), names(manager, lt(Worker::getAge, 30)));
        assertEquals(List.of("Ann", "Bob"), names(manager, lte(Worker::getAge, 30)));
        assertEquals(List.of("Ann"), names(manager, eq(Worker::getName, "Ann")));
        assertEquals(List.of("Bob", "Dan", "Eve"), names(manager, ne(Worker::getName, "Ann")));
        assertEquals(List.of("Ann", "Dan"), names(manager, like(Worker::getName, "%n")));
        assertEquals(List.of("Ann", "Eve"), names(manager, in(Worker::getName, List.of("Eve", "Ann"))));
        assertEquals(List.of("Ann", "Eve"), names(manager, eq(Worker::isActive, true)));
        assertEquals(List.of("Bob"), names(manager, gt(Worker::born, LocalDate.of(1995, 1, 1))));
        assertEquals(List.of("Ann"), names(manager, eq(Worker::getLevel, Level.SENIOR)));
        assertEquals(List.of("Eve"), names(manager, isNull(Worker::getSalary)));
        assertEquals(List.of("Ann", "Bob"), names(manager, isNotNull(Worker::getLevel)));
        assertEquals(List.of("Bob"), names(manager, gt(Worker::getSalary, new BigDecimal("100.5"))));
        assertEquals(List.of("Ann"), names(manager, eq(Worker::getId, 1L)));
        // Together with names of columns
        assertEquals(List.of("Ann", "Dan"), names(manager, or(eq("full_name", "Ann"), eq(Worker::getName, "Dan"))));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void relationshipsAreComparedWithEntities(Kind kind) {
        EntityManager manager = create(kind);

        assertEquals(List.of("Ann", "Bob"), names(manager, eq(Worker::getCity, lviv)));
        assertEquals(List.of("Eve"), names(manager, ne(Worker::getCity, lviv)));
        assertEquals(List.of("Ann", "Bob", "Eve"), names(manager, in(Worker::getCity, List.of(lviv, kyiv))));
        assertEquals(List.of("Dan"), names(manager, isNull(Worker::getCity)));
        assertThrows(IllegalStateException.class, () -> eq(Worker::getCity, new City("Unsaved")));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void calculatesAggregates(Kind kind) {
        EntityManager manager = create(kind);

        assertEquals(new BigDecimal("141"), workers(manager).sum(Worker::getAge));
        assertEquals(0, new BigDecimal("310.75").compareTo(workers(manager).sum(Worker::getSalary)));
        assertEquals(8.0, workers(manager).sum(Worker::getRating).doubleValue(), 1e-9);
        assertEquals(35.25, workers(manager).avg(Worker::getAge), 1e-9);
        // Null does not count as zero
        assertEquals(103.583333333, workers(manager).avg(Worker::getSalary), 1e-6);
        assertEquals(4.0, workers(manager).avg(Worker::getRating), 1e-9);

        int youngest = workers(manager).min(Worker::getAge);
        assertEquals(20, youngest);
        assertEquals(0, new BigDecimal("200.25").compareTo(workers(manager).max(Worker::getSalary)));
        assertEquals("Ann", workers(manager).min(Worker::getName));
        assertEquals(LocalDate.of(2000, 1, 2), workers(manager).max(Worker::born));
        assertEquals(Level.JUNIOR, workers(manager).min(Worker::getLevel));

        AbstractQuery<Worker> older = workers(manager).where(gt(Worker::getAge, 30));
        assertEquals(new BigDecimal("91"), older.sum("age"));
        assertEquals(45.5, older.avg("age"), 1e-9);
        assertEquals("Dan", older.min("full_name"));
        assertEquals(50, older.max("AGE"));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aggregatesOfNothing(Kind kind) {
        AbstractQuery<Worker> nobody = workers(create(kind)).where(gt(Worker::getAge, 1000));

        assertEquals(BigDecimal.ZERO, nobody.sum(Worker::getSalary));
        assertNull(nobody.avg(Worker::getSalary));
        assertNull(nobody.min(Worker::getAge));
        assertNull(nobody.max(Worker::getName));
        assertEquals(List.of(), nobody.groupBy(Worker::getCity).select(count()));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void groups(Kind kind) {
        EntityManager manager = create(kind);

        List<Group> groups = workers(manager)
                .groupBy(Worker::getCity)
                .select(count(), sum(Worker::getSalary), avg(Worker::getAge), min(Worker::getAge), max("full_name"));

        Map<String, Group> byCity = new HashMap<>();
        for (Group group : groups) {
            City city = group.get(Worker::getCity);
            assertEquals(city == null ? null : city.id, group.get("city_id"));
            byCity.put(city == null ? null : city.name, group);
        }
        assertEquals(3, byCity.size());

        Group inLviv = byCity.get("Lviv");
        long workers = inLviv.get(count());
        int youngest = inLviv.get(min(Worker::getAge));
        assertEquals(2, workers);
        assertEquals(20, youngest);
        assertEquals(25.0, inLviv.get(avg(Worker::getAge)), 1e-9);
        assertEquals(0, new BigDecimal("300.75").compareTo(inLviv.get(sum(Worker::getSalary))));
        assertEquals("Bob", inLviv.get(max(Worker::getName)));

        assertEquals(BigDecimal.ZERO, byCity.get("Kyiv").get(sum(Worker::getSalary)));
        assertEquals("Dan", byCity.get(null).get(max("full_name")));
        // Loaded once for all groups
        assertSame(inLviv.get(Worker::getCity), inLviv.get(Worker::getCity));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void groupsBySeveralFieldsAndWithACondition(Kind kind) {
        EntityManager manager = create(kind);

        List<Group> groups = workers(manager)
                .where(isNotNull(Worker::getCity))
                .groupBy(Worker::isActive, Worker::getLevel)
                .select(count());

        assertEquals(3, groups.size());
        for (Group group : groups) {
            boolean active = group.get(Worker::isActive);
            assertEquals(group.get(Worker::getLevel) != Level.JUNIOR, active);
            assertEquals(1L, group.get(count()));
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void differentValuesWithoutAggregates(Kind kind) {
        EntityManager manager = create(kind);
        Worker same = new Worker("Same", 1, "10.00", null);
        manager.save(same, Worker.class);

        // 10 and 10.00 are the same number
        assertEquals(4, workers(manager).groupBy(Worker::getSalary).select().size());
        assertEquals(2, workers(manager).groupBy("active").select().size());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aggregatesSeeTheCurrentTransaction(Kind kind) {
        EntityManager manager = create(kind);

        try (Transaction ignored = manager.beginTransaction()) {
            manager.save(new Worker("New", 59, null, null), Worker.class);
            assertEquals(new BigDecimal("200"), workers(manager).sum(Worker::getAge));
        }
        assertEquals(new BigDecimal("141"), workers(manager).sum(Worker::getAge));
    }

    @ParameterizedTest
    @EnumSource(
            value = Kind.class,
            names = {"JDBC", "MEMORY"})
    void impossibleAggregatesAreRejectedEverywhere(Kind kind) {
        AbstractQuery<Worker> query = workers(create(kind));

        assertThrows(IllegalArgumentException.class, () -> query.sum("full_name"));
        assertThrows(IllegalArgumentException.class, () -> query.avg("born"));
        assertThrows(IllegalArgumentException.class, () -> query.max(Worker::isActive));
        assertThrows(IllegalArgumentException.class, () -> query.min(Worker::getToken));
        assertThrows(IllegalArgumentException.class, () -> query.sum("nope"));
        assertThrows(IllegalArgumentException.class, () -> query.groupBy("nope"));
        assertThrows(IllegalArgumentException.class, () -> query.groupBy(new String[0]));

        Group group = query.groupBy(Worker::getAge).select(count()).getFirst();
        assertThrows(IllegalArgumentException.class, () -> group.get(Worker::getName));
        assertThrows(IllegalArgumentException.class, () -> group.get(avg(Worker::getAge)));
    }

    @Test
    void mistakesThatTheCompilerCannotSee() {
        EntityManager manager = create(Kind.MEMORY);

        assertMessage("User::getAge", () -> gt((Worker worker) -> worker.getAge(), 1));
        assertMessage("nickname", () -> eq(Worker::getNickname, "x"));
        assertMessage("[hall, number]", () -> eq(Seat::getId, new SeatId(1, 2)));
        assertMessage("Worker.age", () -> eq(Worker::getAge, "30"));
        assertMessage("Worker.age", () -> in(Worker::getAge, Arrays.asList(30, "31")));
        assertMessage("City", () -> workers(manager).where(eq(City::getName, "Lviv")));
        assertMessage("City", () -> workers(manager).where(or(eq(Worker::getName, "Ann"), eq(City::getName, "Lviv"))));
        assertMessage("City", () -> workers(manager).sort(Sort.desc(City::getName)));
        assertMessage("City", () -> workers(manager).groupBy(Worker::getAge).select(max(City::getName)));
    }

    private static void assertMessage(String expected, Runnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(e.getMessage().contains(expected), e.getMessage());
    }

    private static AbstractQuery<Worker> workers(EntityManager manager) {
        return manager.query(Worker.class);
    }
}
