package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.json.JsonFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

class FileOneToOneTest {

    public static class Account {
        @PrimaryKey
        private Long id;

        private String name;

        @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
        private Profile profile;

        @OneToOne
        private Badge badge;

        public Account() {}

        Account(String name, Profile profile, Badge badge) {
            this.name = name;
            this.profile = profile;
            this.badge = badge;
        }
    }

    public static class Profile {
        @PrimaryKey
        private Long id;

        private String bio;

        @OneToOne(mappedBy = "profile")
        private Account account;

        public Profile() {}

        Profile(String bio) {
            this.bio = bio;
        }

        public Long getId() {
            return id;
        }

        public String getBio() {
            return bio;
        }

        public void setBio(String bio) {
            this.bio = bio;
        }
    }

    public static class Badge {
        @PrimaryKey(strategy = GenerationType.UUID)
        private UUID id;

        private String label;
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
        for (Class<?> clazz : List.of(Account.class, Profile.class, Badge.class)) {
            typed.register(emptyFile(format, clazz.getSimpleName()), clazz);
        }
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

    private Account savedAccount(FileEntityManager<FileDescriptor> manager, String name) {
        Badge badge = new Badge();
        badge.label = name + " badge";
        manager.save(badge, Badge.class);
        Account account = new Account(name, new Profile(name + " bio"), badge);
        assertEquals(1, manager.save(account, Account.class));
        return account;
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void loadsEagerAndLazyEntities(String format) throws IOException {
        var manager = manager(format);
        Account saved = savedAccount(manager, "a");
        manager.save(new Account("alone", null, null), Account.class);
        assertNotNull(saved.profile.id);

        for (Account loaded : List.of(
                manager.findById(saved.id, Account.class),
                manager.findAll(Account.class).getFirst(),
                manager.query(Account.class)
                        .where(eq("badge_id", saved.badge.id))
                        .first())) {
            assertEquals("a badge", loaded.badge.label);
            assertEquals(saved.profile.id, loaded.profile.getId());
            assertFalse(LazyEntities.isLoaded(loaded.profile));
            assertEquals("a bio", loaded.profile.getBio());
            assertSame(loaded, LazyEntities.unwrap(loaded.profile).account);
        }

        assertEquals("a", manager.findById(saved.profile.id, Profile.class).account.name);
        assertNull(manager.findAll(Account.class).getLast().profile);
        assertNull(manager.findAll(Account.class).getLast().badge);
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void updateCascadesAndKeepsOtherRows(String format) throws IOException {
        var manager = manager(format);
        Account first = savedAccount(manager, "a");
        Account second = savedAccount(manager, "b");

        Account loaded = manager.findById(first.id, Account.class);
        loaded.name = "changed";
        loaded.profile.setBio("new bio");
        assertEquals(1, manager.update(loaded, Account.class));

        assertEquals("new bio", manager.findById(first.profile.id, Profile.class).bio);
        Account other = manager.findById(second.id, Account.class);
        assertEquals("b bio", other.profile.getBio());
        assertEquals("b badge", other.badge.label);
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void everyDeleteCascades(String format) throws IOException {
        var manager = manager(format);
        List<Account> saved = List.of("a", "b", "c", "d", "e").stream()
                .map(name -> savedAccount(manager, name))
                .toList();

        assertEquals(1, manager.deleteById(saved.get(0).id, Account.class));
        assertEquals(4, manager.findAll(Profile.class).size());
        assertEquals(1, manager.delete(saved.get(1), Account.class));
        assertEquals(3, manager.findAll(Profile.class).size());
        assertEquals(1, manager.query(Account.class).where(eq("name", "c")).delete());
        assertEquals(2, manager.findAll(Profile.class).size());
        assertEquals(2, manager.deleteAll(Account.class));
        assertTrue(manager.findAll(Profile.class).isEmpty());
        assertEquals(5, manager.findAll(Badge.class).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void brokenReferencesAreReported(String format) throws IOException {
        var manager = manager(format);
        Account unsavedBadge = new Account("a", null, new Badge());
        assertThrows(IllegalStateException.class, () -> manager.save(unsavedBadge, Account.class));
        assertTrue(manager.findAll(Account.class).isEmpty());

        Account saved = savedAccount(manager, "b");
        manager.deleteById(saved.badge.id, Badge.class);
        assertThrows(IllegalStateException.class, () -> manager.findById(saved.id, Account.class));
    }
}
