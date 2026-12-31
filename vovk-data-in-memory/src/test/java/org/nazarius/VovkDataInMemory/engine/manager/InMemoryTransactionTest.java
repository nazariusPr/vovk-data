package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemoryTransactionTest {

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

    private final InMemoryStorage storage = new InMemoryStorage();
    private final DefaultInMemoryEntityManager manager = newManager();

    private DefaultInMemoryEntityManager newManager() {
        return new DefaultInMemoryEntityManager(storage, SchemaMode.UPDATE);
    }

    private static <T> T inAnotherThread(Callable<T> action) throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return executor.submit(action).get();
        }
    }

    @Test
    void commitStoresEverything() throws Exception {
        Account account = new Account(1);
        Team team = new Team();
        team.players.add(new Player(team, "a"));

        try (Transaction transaction = manager.beginTransaction()) {
            manager.save(account, Account.class);
            account.balance = 10;
            manager.update(account, Account.class);
            manager.save(team, Team.class);

            assertEquals(10, manager.findById(account.id, Account.class).balance);
            assertEquals(1, manager.findById(team.id, Team.class).players.size());
            assertEquals(
                    0, inAnotherThread(() -> manager.findAll(Account.class)).size());
            transaction.commit();
        }

        assertEquals(10, newManager().findById(account.id, Account.class).balance);
        assertEquals(1, newManager().findById(team.id, Team.class).players.size());
    }

    @Test
    void rollbackUndoesEveryKindOfChange() {
        Account first = new Account(1);
        Account second = new Account(2);
        manager.saveAll(List.of(first, second), Account.class);
        manager.findById(first.id, Account.class);
        manager.findById(second.id, Account.class);

        Account added = new Account(3);
        Transaction transaction = manager.beginTransaction();
        manager.save(added, Account.class);
        assertNotNull(added.id);
        first.balance = 99;
        manager.update(first, Account.class);
        assertEquals(99, manager.findById(first.id, Account.class).balance);
        manager.deleteById(second.id, Account.class);
        assertNull(manager.findById(second.id, Account.class));
        manager.deleteWhere(account -> account.balance == 3, Account.class);
        manager.deleteAll(Account.class);
        assertEquals(0, manager.query(Account.class).count());
        transaction.rollback();

        assertNull(added.id);
        assertEquals(1, manager.findById(first.id, Account.class).balance);
        assertEquals(2, manager.findById(second.id, Account.class).balance);
        assertEquals(2, newManager().findAll(Account.class).size());
    }

    @Test
    void deletedRowsAreGoneAfterTheCommit() {
        Account account = new Account(1);
        manager.saveAll(List.of(account, new Account(2)), Account.class);
        manager.findById(account.id, Account.class);

        manager.inTransaction(() -> manager.deleteById(account.id, Account.class));

        assertNull(manager.findById(account.id, Account.class));
        assertEquals(1, manager.findAll(Account.class).size());
    }

    @Test
    void aFailedSaveCannotBeCommittedHalfway() {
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

    @Test
    void concurrentTransactionsDoNotLoseChanges() throws Exception {
        Account account = new Account(0);
        manager.save(account, Account.class);

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < 300; i++) {
                boolean fails = i % 3 == 0;
                // Managers that share a storage are isolated from each other as well
                DefaultInMemoryEntityManager own = i % 2 == 0 ? manager : newManager();
                results.add(executor.submit(() -> {
                    try (Transaction transaction = own.beginTransaction()) {
                        Account current = own.findById(account.id, Account.class);
                        current.balance++;
                        own.update(current, Account.class);
                        own.save(new Account(-1), Account.class);
                        if (!fails) {
                            transaction.commit();
                        }
                    }
                }));
                results.add(executor.submit(() -> own.save(new Account(-1), Account.class)));
            }
            for (Future<?> result : results) {
                result.get();
            }
        }

        assertEquals(200, newManager().findById(account.id, Account.class).balance);
        assertEquals(1 + 200 + 300, manager.findAll(Account.class).size());
    }

    @Test
    void aChangeByAnotherManagerInTheSameThreadIsNotOverwritten() {
        Account account = new Account(1);
        Account other = new Account(1);
        manager.saveAll(List.of(account, other), Account.class);

        Transaction transaction = manager.beginTransaction();
        other.balance = 5;
        manager.update(other, Account.class);
        account.balance = 5;
        manager.update(account, Account.class);
        account.balance = 7;
        newManager().update(account, Account.class);

        assertThrows(TransactionException.class, transaction::commit);
        assertEquals(7, newManager().findById(account.id, Account.class).balance);
        assertEquals(1, newManager().findById(other.id, Account.class).balance);
    }
}
