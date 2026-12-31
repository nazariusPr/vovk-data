package org.nazarius.VovkORM.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.api.DataTransfer;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.enums.ConflictMode;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataInMemory.engine.manager.DefaultInMemoryEntityManager;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;
import org.nazarius.VovkORM.datasource.BasicDataSource;

/** Unique columns have to behave the same in every data source, whether or not it knows them itself */
class UniqueColumnTest {

    enum Kind {
        JDBC,
        CSV,
        JSON,
        XML,
        MEMORY
    }

    @Entity(name = "users")
    public static class User {
        @PrimaryKey
        private Long id;

        @Column(unique = true)
        private String email;

        @Column(unique = true)
        private BigDecimal code;

        private String name;

        public User() {}

        User(String email, String name) {
            this.email = email;
            this.name = name;
        }
    }

    @Entity(name = "passports")
    public static class Passport {
        @PrimaryKey
        private Long id;

        private String number;

        @OneToOne
        private User holder;

        public Passport() {}

        Passport(String number, User holder) {
            this.number = number;
            this.holder = holder;
        }
    }

    @TempDir
    Path directory;

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTakenValueCannotBeSaved(Kind kind) {
        EntityManager manager = create(kind);
        manager.save(new User("ann@mail.com", "Ann"), User.class);
        User other = new User("ann@mail.com", "Other");

        assertThrows(RuntimeException.class, () -> manager.save(other, User.class));
        assertNull(other.id);
        assertEquals(1, manager.query(User.class).count());

        other.email = "other@mail.com";
        manager.save(other, User.class);
        assertEquals("Other", manager.findById(other.id, User.class).name);
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void entitiesSavedTogetherCannotShareAValue(Kind kind) {
        EntityManager manager = create(kind);
        List<User> users = List.of(new User("a", "1"), new User("b", "2"), new User("a", "3"));

        assertThrows(RuntimeException.class, () -> manager.saveAll(users, User.class));

        assertEquals(0, manager.query(User.class).count());
        users.forEach(user -> assertNull(user.id));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void nullCanRepeat(Kind kind) {
        EntityManager manager = create(kind);
        User user = new User(null, "1");
        manager.save(user, User.class);
        manager.saveAll(List.of(new User(null, "2"), new User(null, "3")), User.class);

        user.name = "changed";
        assertEquals(1, manager.update(user, User.class));
        assertEquals(3, manager.query(User.class).count());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void anEmptyTextIsAValueUnlessTheFormatCannotKeepIt(Kind kind) {
        EntityManager manager = create(kind);
        manager.save(new User("", "1"), User.class);
        User second = new User("", "2");

        if (kind == Kind.CSV) {
            assertEquals(1, manager.save(second, User.class));
        } else {
            assertThrows(RuntimeException.class, () -> manager.save(second, User.class));
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void updateChecksOnlyOtherEntities(Kind kind) {
        EntityManager manager = create(kind);
        User ann = new User("ann@mail.com", "Ann");
        User bob = new User("bob@mail.com", "Bob");
        manager.saveAll(List.of(ann, bob), User.class);

        ann.name = "Anna";
        assertEquals(1, manager.update(ann, User.class));

        bob.email = "ann@mail.com";
        assertThrows(RuntimeException.class, () -> manager.update(bob, User.class));
        assertEquals("bob@mail.com", manager.findById(bob.id, User.class).email);

        // Free again once its owner has another one
        ann.email = "anna@mail.com";
        manager.update(ann, User.class);
        assertEquals(1, manager.update(bob, User.class));

        manager.delete(bob, User.class);
        manager.save(new User("ann@mail.com", "New"), User.class);
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void updatingAMissingEntityIsNotAConflict(Kind kind) {
        EntityManager manager = create(kind);
        manager.save(new User("ann@mail.com", "Ann"), User.class);
        User missing = new User("ann@mail.com", "Missing");
        missing.id = 99L;

        assertEquals(0, manager.update(missing, User.class));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void numbersAreComparedByValue(Kind kind) {
        EntityManager manager = create(kind);
        User first = new User("a", "1");
        first.code = new BigDecimal("10.5");
        manager.save(first, User.class);
        User second = new User("b", "2");
        second.code = new BigDecimal("10.50");

        assertThrows(RuntimeException.class, () -> manager.save(second, User.class));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aOneToOneRelationshipHasOneOwner(Kind kind) {
        EntityManager manager = create(kind);
        User user = new User("ann@mail.com", "Ann");
        manager.save(user, User.class);
        manager.save(new Passport("A1", user), Passport.class);

        assertThrows(RuntimeException.class, () -> manager.save(new Passport("B2", user), Passport.class));
        manager.saveAll(List.of(new Passport("C3", null), new Passport("D4", null)), Passport.class);
        assertEquals(3, manager.query(Passport.class).count());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aFailedSaveRollsTheTransactionBack(Kind kind) {
        EntityManager manager = create(kind);
        manager.save(new User("ann@mail.com", "Ann"), User.class);

        assertThrows(
                RuntimeException.class,
                () -> manager.inTransaction(() -> {
                    manager.save(new User("bob@mail.com", "Bob"), User.class);
                    // Sees what the transaction has saved so far
                    manager.save(new User("bob@mail.com", "Bob 2"), User.class);
                }));

        assertEquals(1, manager.query(User.class).count());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void copyingFailsInEveryConflictMode(Kind kind) {
        EntityManager source = create(Kind.MEMORY);
        source.saveAll(List.of(new User("new@mail.com", "New"), new User("ann@mail.com", "Ann 2")), User.class);
        EntityManager target = create(kind);
        target.save(new User("ann@mail.com", "Ann"), User.class);
        source.deleteById(1L, User.class);
        source.save(new User("third@mail.com", "Third"), User.class);

        for (ConflictMode mode : ConflictMode.values()) {
            DataTransfer transfer = DataTransfer.from(source).to(target).onConflict(mode);
            assertThrows(RuntimeException.class, () -> transfer.copy(User.class));
            assertEquals(1, target.query(User.class).count());
            assertEquals("Ann", target.findById(1L, User.class).name);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void replacingWithTheSameValueIsNotAConflict(Kind kind) {
        EntityManager source = create(Kind.MEMORY);
        source.save(new User("ann@mail.com", "Anna"), User.class);
        EntityManager target = create(kind);
        target.save(new User("ann@mail.com", "Ann"), User.class);

        DataTransfer.from(source).to(target).onConflict(ConflictMode.REPLACE).copy(User.class);

        assertEquals("Anna", target.findById(1L, User.class).name);
    }

    @Test
    void entitiesThatAlreadyShareAValueCanStillBeChanged() throws IOException {
        Files.writeString(directory.resolve("users.csv"), "id,email,code,name\n1,a,,Ann\n2,a,,Bob\n3,c,,Eve\n");
        EntityManager manager = new CsvEntityManager(directory);

        User bob = manager.findById(2L, User.class);
        bob.name = "Bobby";
        assertEquals(1, manager.update(bob, User.class));
        manager.save(new User("d", "Dan"), User.class);

        User eve = manager.findById(3L, User.class);
        eve.email = "a";
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> manager.update(eve, User.class));
        assertTrue(e.getMessage().contains("User 3") && e.getMessage().contains("email"), e.getMessage());

        bob.email = "b";
        assertEquals(1, manager.update(bob, User.class));
    }

    private EntityManager create(Kind kind) {
        Path files = directory.resolve(UUID.randomUUID().toString());
        return switch (kind) {
            case JDBC -> createDatabase();
            case CSV -> new CsvEntityManager(files);
            case JSON -> new JsonEntityManager(files);
            case XML -> new XmlEntityManager(files);
            case MEMORY -> new DefaultInMemoryEntityManager(new InMemoryStorage(), SchemaMode.UPDATE);
        };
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
