package org.nazarius.VovkDataFiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvEntityManager;
import org.nazarius.VovkDataFiles.csv.CsvFileDescriptor;
import org.nazarius.VovkDataFiles.json.JsonEntityManager;
import org.nazarius.VovkDataFiles.json.JsonFileDescriptor;
import org.nazarius.VovkDataFiles.xml.XmlEntityManager;
import org.nazarius.VovkDataFiles.xml.XmlFileDescriptor;

class FileTransactionTest {

    @Entity(name = "accounts")
    public static class Account {
        @PrimaryKey
        private Long id;

        private int balance;

        public Account() {}

        Account(int balance) {
            this.balance = balance;
        }
    }

    @Entity(name = "teams")
    public static class Team {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "team", cascade = CascadeType.ALL)
        private List<Player> players = new ArrayList<>();
    }

    @Entity(name = "players")
    public static class Player {
        @PrimaryKey
        private Long id;

        @Validate(notNull = true)
        private String name;

        @ManyToOne
        private Team team;

        public Player() {}

        Player(Team team, String name) {
            this.team = team;
            this.name = name;
        }
    }

    @TempDir
    Path directory;

    private FileEntityManager<?> manager(String format) {
        return switch (format) {
            case "csv" -> new CsvEntityManager(directory);
            case "json" -> new JsonEntityManager(directory);
            default -> new XmlEntityManager(directory);
        };
    }

    private static <T> T inAnotherThread(Callable<T> action) throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return executor.submit(action).get();
        }
    }

    @AfterEach
    void leavesNoCopiesBehind() throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            assertEquals(
                    List.of(),
                    files.filter(file -> file.toString().endsWith(".tmp")).toList());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void commitStoresEverything(String format) throws Exception {
        FileEntityManager<?> manager = manager(format);
        Account account = new Account(1);
        Team team = new Team();
        team.players.add(new Player(team, "a"));

        try (Transaction transaction = manager.beginTransaction()) {
            manager.save(account, Account.class);
            manager.save(new Account(2), Account.class);
            account.balance = 10;
            manager.update(account, Account.class);
            manager.save(team, Team.class);

            assertEquals(10, manager.findById(account.id, Account.class).balance);
            assertEquals("a", manager.findById(team.id, Team.class).players.getFirst().name);
            assertEquals(
                    0, inAnotherThread(() -> manager.findAll(Account.class)).size());
            transaction.commit();
        }

        FileEntityManager<?> next = manager(format);
        assertEquals(10, next.findById(account.id, Account.class).balance);
        assertEquals(2, next.findAll(Account.class).size());
        assertEquals(1, next.findById(team.id, Team.class).players.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void rollbackLeavesTheFilesAsTheyWere(String format) throws IOException {
        FileEntityManager<?> manager = manager(format);
        Account first = new Account(1);
        Account second = new Account(2);
        manager.saveAll(List.of(first, second), Account.class);
        manager.findById(first.id, Account.class);
        manager.findById(second.id, Account.class);
        Path file = directory.resolve("accounts." + format);
        String content = Files.readString(file);

        Account added = new Account(3);
        Transaction transaction = manager.beginTransaction();
        manager.save(added, Account.class);
        assertNotNull(added.id);
        first.balance = 99;
        manager.update(first, Account.class);
        assertEquals(99, manager.findById(first.id, Account.class).balance);
        manager.deleteById(second.id, Account.class);
        assertNull(manager.findById(second.id, Account.class));
        manager.deleteAll(Account.class);
        assertEquals(0, manager.query(Account.class).count());
        transaction.rollback();

        assertEquals(content, Files.readString(file));
        assertNull(added.id);
        assertEquals(1, manager.findById(first.id, Account.class).balance);
        assertEquals(2, manager.findById(second.id, Account.class).balance);
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void aFailedSaveCannotBeCommittedHalfway(String format) {
        FileEntityManager<?> manager = manager(format);
        Team team = new Team();
        team.players.add(new Player(team, null));

        assertThrows(
                TransactionException.class,
                () -> manager.inTransaction(() -> {
                    manager.save(new Account(1), Account.class);
                    assertThrows(IllegalArgumentException.class, () -> manager.save(team, Team.class));
                }));

        assertNull(team.id);
        assertTrue(manager.findAll(Team.class).isEmpty());
        assertTrue(manager.findAll(Account.class).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json", "xml"})
    void concurrentTransactionsDoNotLoseChanges(String format) throws Exception {
        FileEntityManager<?> manager = manager(format);
        Account account = new Account(0);
        manager.save(account, Account.class);

        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                boolean fails = i % 3 == 0;
                results.add(executor.submit(() -> {
                    try (Transaction transaction = manager.beginTransaction()) {
                        Account current = manager.findById(account.id, Account.class);
                        current.balance++;
                        manager.update(current, Account.class);
                        if (!fails) {
                            transaction.commit();
                        }
                    }
                }));
                results.add(executor.submit(() -> manager.save(new Account(-1), Account.class)));
            }
            for (Future<?> result : results) {
                result.get();
            }
        }

        assertEquals(20, manager.findById(account.id, Account.class).balance);
        assertEquals(31, manager.findAll(Account.class).size());
    }

    @Test
    void filesWithALayoutOfTheirOwnKeepIt() throws IOException {
        Path csv = directory.resolve("a.csv");
        Path json = directory.resolve("a.json");
        Path xml = directory.resolve("a.xml");
        Files.writeString(csv, "note;balance;id\nx;1;1\n");
        Files.writeString(json, "{\"items\":[{\"id\":1,\"balance\":1}]}");
        Files.writeString(xml, "<r><item><id>1</id><balance>1</balance></item></r>");
        CsvEntityManager csvManager = new CsvEntityManager();
        csvManager.register(new CsvFileDescriptor(csv, true, ';'), Account.class);
        JsonEntityManager jsonManager = new JsonEntityManager();
        jsonManager.register(new JsonFileDescriptor(json, "items"), Account.class);
        XmlEntityManager xmlManager = new XmlEntityManager();
        xmlManager.register(new XmlFileDescriptor(xml, "item"), Account.class);

        for (FileEntityManager<?> manager : List.of(csvManager, jsonManager, xmlManager)) {
            manager.inTransaction(() -> manager.save(new Account(2), Account.class));
            assertEquals(2, manager.findById(2L, Account.class).balance);
        }

        assertEquals(List.of("note;balance;id", "x;1;1", ";2;2"), Files.readAllLines(csv));
        assertTrue(Files.readString(json).startsWith("{\"items\":["));
        assertTrue(Files.readString(xml).contains("<item>"));
    }

    @Test
    void readingDoesNotRewriteAFile() throws IOException {
        Path file = directory.resolve("accounts.csv");
        String content = "\"id\",\"balance\"\n1,1\n";
        Files.writeString(file, content);
        FileEntityManager<?> manager = manager("csv");

        assertEquals(
                1, manager.inTransaction(() -> manager.findAll(Account.class)).size());

        assertEquals(content, Files.readString(file));
    }

    @Test
    void aChangeByAnotherProgramIsNotOverwritten() throws IOException {
        FileEntityManager<?> manager = manager("csv");
        Account account = new Account(1);
        manager.save(new Account(0), Account.class);
        manager.findAll(Player.class);
        Path file = directory.resolve("accounts.csv");
        String foreign = "id,balance\n7,7\n";

        Transaction transaction = manager.beginTransaction();
        manager.save(new Player(null, "a"), Player.class);
        manager.save(account, Account.class);
        Files.writeString(file, foreign);

        assertThrows(TransactionException.class, transaction::commit);
        assertEquals(foreign, Files.readString(file));
        assertNull(account.id);
        assertTrue(manager.findAll(Player.class).isEmpty());
    }

    // Only Windows refuses to replace a file that is open
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aCommitThatFailsHalfwayRestoresTheFirstFile() throws IOException {
        FileEntityManager<?> manager = manager("csv");
        manager.findAll(Account.class);
        manager.findAll(Player.class);

        Transaction transaction = manager.beginTransaction();
        manager.save(new Account(1), Account.class);
        manager.save(new Player(null, "a"), Player.class);
        try (RandomAccessFile open =
                new RandomAccessFile(directory.resolve("players.csv").toFile(), "r")) {
            assertThrows(TransactionException.class, transaction::commit);
        }

        assertTrue(manager.findAll(Account.class).isEmpty());
        assertTrue(manager.findAll(Player.class).isEmpty());
        // Nothing stays locked
        assertEquals(1, manager.save(new Account(1), Account.class));
    }
}
