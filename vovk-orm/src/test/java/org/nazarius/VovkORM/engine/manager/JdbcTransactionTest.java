package org.nazarius.VovkORM.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.datasource.BasicDataSource;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.builder.Update;

class JdbcTransactionTest {

    @Entity(name = "accounts")
    public static class Account {
        @PrimaryKey
        private Long id;

        @Column(unique = true)
        private String name;

        private int balance;

        public Account() {}

        Account(String name, int balance) {
            this.name = name;
            this.balance = balance;
        }
    }

    @Entity(name = "teams")
    public static class Team {
        @PrimaryKey
        private Long id;

        private String city;

        @OneToMany(mappedBy = "team", cascade = CascadeType.ALL)
        private List<Player> players = new ArrayList<>();
    }

    @Entity(name = "players")
    public static class Player {
        @PrimaryKey
        private Long id;

        @Column(unique = true)
        private String name;

        @ManyToOne
        private Team team;

        public Player() {}

        Player(Team team, String name) {
            this.team = team;
            this.name = name;
        }
    }

    // Refers to accounts, while Account does not know about it
    @Entity(name = "payments")
    public static class Payment {
        @PrimaryKey
        private Long id;

        private int amount;

        @ManyToOne
        private Account account;
    }

    private DataSource dataSource;
    private JdbcEntityManager manager;
    private final AtomicInteger open = new AtomicInteger();
    private final List<Boolean> autoCommitOnClose = new ArrayList<>();
    private boolean failOnCommit;

    @BeforeEach
    void createManager() {
        dataSource = new BasicDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        manager = new JdbcEntityManager(watched(dataSource), SchemaMode.UPDATE);
        manager.register(Account.class, Team.class);
    }

    private JdbcEntityManager otherManager() {
        return new JdbcEntityManager(dataSource);
    }

    private static <T> T inAnotherThread(java.util.concurrent.Callable<T> action) throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return executor.submit(action).get();
        }
    }

    @Test
    void commitStoresEverything() throws Exception {
        Account account = new Account("a", 1);
        try (Transaction transaction = manager.beginTransaction()) {
            manager.save(account, Account.class);
            manager.save(new Account("b", 2), Account.class);
            account.balance = 10;
            manager.update(account, Account.class);

            assertEquals(2, manager.query(Account.class).count());
            assertEquals(10, manager.findById(account.id, Account.class).balance);
            assertEquals(
                    0, inAnotherThread(() -> manager.findAll(Account.class)).size());

            transaction.commit();
            assertFalse(transaction.isActive());
        }

        assertEquals(10, manager.findById(account.id, Account.class).balance);
        assertEquals(2, otherManager().findAll(Account.class).size());
        assertEquals(0, open.get());
    }

    @Test
    void rollbackUndoesEveryKindOfChange() {
        Account first = new Account("a", 1);
        Account second = new Account("b", 2);
        manager.saveAll(List.of(first, second), Account.class);
        // Now both are in the cache, which must not change either
        manager.findById(first.id, Account.class);
        manager.findById(second.id, Account.class);

        Account added = new Account("c", 3);
        Transaction transaction = manager.beginTransaction();
        manager.save(added, Account.class);
        assertNotNull(added.id);
        manager.update(Update.update("accounts").set("balance", 99));
        assertEquals(99, manager.findById(first.id, Account.class).balance);
        manager.deleteById(second.id, Account.class);
        assertNull(manager.findById(second.id, Account.class));
        manager.query(Account.class).where(eq("name", "a")).delete();
        manager.deleteAll(Account.class);
        transaction.rollback();

        assertNull(added.id);
        assertEquals(1, manager.findById(first.id, Account.class).balance);
        assertEquals(2, manager.findById(second.id, Account.class).balance);
        assertEquals(2, manager.findAll(Account.class).size());
        assertEquals(1, manager.save(added, Account.class));
    }

    @Test
    void othersReadAndCacheOldStateOnlyUntilTheCommit() throws Exception {
        Account account = new Account("a", 1);
        manager.save(account, Account.class);

        manager.inTransaction(() -> {
            manager.update(Update.update("accounts").set("balance", 5));
            try {
                assertEquals(1, inAnotherThread(() -> manager.findById(account.id, Account.class)).balance);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });

        assertEquals(5, manager.findById(account.id, Account.class).balance);
    }

    @Test
    void closingWithoutACommitRollsBack() {
        try (Transaction transaction = manager.beginTransaction()) {
            manager.save(new Account("a", 1), Account.class);
            assertTrue(transaction.isActive());
        }

        assertEquals(0, manager.findAll(Account.class).size());
        assertEquals(0, open.get());
        assertFalse(autoCommitOnClose.contains(false), "a pool must get its connections back as they were");
    }

    @Test
    void inTransactionCommitsOrRollsBack() {
        int saved = manager.inTransaction(() -> manager.save(new Account("a", 1), Account.class));
        assertEquals(1, saved);

        IllegalArgumentException failure = new IllegalArgumentException("no");
        assertSame(
                failure,
                assertThrows(
                        IllegalArgumentException.class,
                        () -> manager.inTransaction(() -> {
                            manager.save(new Account("b", 1), Account.class);
                            throw failure;
                        })));

        assertEquals(1, manager.findAll(Account.class).size());
        assertEquals(0, open.get());
    }

    @Test
    void nestedActionsTakePartInTheOuterTransaction() {
        manager.inTransaction(() -> {
            manager.save(new Account("a", 1), Account.class);
            manager.inTransaction(() -> manager.save(new Account("b", 1), Account.class));
            assertThrows(IllegalStateException.class, manager::beginTransaction);
        });
        assertEquals(2, manager.findAll(Account.class).size());

        assertThrows(
                TransactionException.class,
                () -> manager.inTransaction(() -> {
                    manager.save(new Account("c", 1), Account.class);
                    assertThrows(
                            IllegalArgumentException.class,
                            () -> manager.inTransaction(() -> {
                                throw new IllegalArgumentException();
                            }));
                }));
        assertEquals(2, manager.findAll(Account.class).size());
    }

    @Test
    void aFailedSaveCannotBeCommittedHalfway() {
        manager.save(new Account("a", 1), Account.class);
        Team team = new Team();
        team.players.add(new Player(team, "same"));
        team.players.add(new Player(team, "same"));
        Account other = new Account("b", 1);

        Transaction transaction = manager.beginTransaction();
        manager.save(other, Account.class);
        DataAccessException failure = assertThrows(DataAccessException.class, () -> manager.save(team, Team.class));
        assertNull(team.id);

        assertSame(
                failure,
                assertThrows(TransactionException.class, transaction::commit).getCause());
        assertFalse(transaction.isActive());
        assertNull(other.id);
        assertTrue(manager.findAll(Team.class).isEmpty());
        assertEquals(1, manager.findAll(Account.class).size());
    }

    @Test
    void aFailedCommitIsRolledBack() {
        Account account = new Account("a", 1);
        failOnCommit = true;
        Transaction transaction = manager.beginTransaction();
        manager.save(account, Account.class);

        assertThrows(DataAccessException.class, transaction::commit);
        failOnCommit = false;

        assertNull(account.id);
        assertEquals(0, open.get());
        assertEquals(0, manager.findAll(Account.class).size());
    }

    @Test
    void aTransactionEndsOnceAndInItsOwnThread() throws Exception {
        Transaction transaction = manager.beginTransaction();
        inAnotherThread(() -> assertThrows(IllegalStateException.class, transaction::commit));
        assertTrue(transaction.isActive());

        transaction.commit();
        assertThrows(IllegalStateException.class, transaction::commit);
        assertThrows(IllegalStateException.class, transaction::rollback);
        transaction.close();

        // An old handle does not affect the next transaction
        Transaction next = manager.beginTransaction();
        manager.save(new Account("a", 1), Account.class);
        transaction.close();
        next.commit();
        assertEquals(1, manager.findAll(Account.class).size());
    }

    @Test
    void lazyCollectionsAreLoadedWithinTheTransaction() {
        Team team = new Team();
        team.players.add(new Player(team, "a"));
        manager.inTransaction(() -> {
            manager.save(team, Team.class);
            assertEquals(1, manager.findById(team.id, Team.class).players.size());
            assertEquals(1, open.get());
        });
        assertEquals(1, manager.findById(team.id, Team.class).players.size());
    }

    @Test
    void tablesAreCreatedBeforeTheTransactionUsesItsConnection() {
        JdbcEntityManager fresh = new JdbcEntityManager(
                watched(new BasicDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "")),
                SchemaMode.UPDATE);

        fresh.inTransaction(() -> fresh.save(new Account("a", 1), Account.class));

        assertEquals(1, fresh.findAll(Account.class).size());
    }

    @Test
    void tablesAreNotCreatedInTheMiddleOfATransaction() {
        Account account = new Account("a", 1);
        String message = assertThrows(
                        IllegalStateException.class,
                        () -> manager.inTransaction(() -> {
                            manager.save(account, Account.class);
                            manager.findAll(Payment.class);
                        }))
                .getMessage();
        assertTrue(message.contains("register(Payment.class)"), message);
        assertTrue(manager.findAll(Account.class).isEmpty());

        manager.register(Payment.class);
        // For another manager the table is new, but it already exists
        JdbcEntityManager other = new JdbcEntityManager(dataSource, SchemaMode.UPDATE);
        other.inTransaction(() -> {
            other.save(account, Account.class);
            Payment payment = new Payment();
            payment.account = account;
            other.save(payment, Payment.class);
        });
        assertEquals("a", manager.findAll(Payment.class).getFirst().account.name);
    }

    @Test
    void aMissingTableDoesNotSpoilTheTransaction() {
        manager.inTransaction(() -> {
            manager.save(new Account("a", 1), Account.class);
            assertThrows(IllegalStateException.class, () -> manager.findAll(Payment.class));
            manager.save(new Account("b", 1), Account.class);
        });
        assertEquals(2, manager.fetchStore(Select.select("id").from("accounts")).size());
    }

    private DataSource watched(DataSource source) {
        return proxy(DataSource.class, source, (name, call) -> {
            Object result = call.run();
            if (!name.equals("getConnection")) {
                return result;
            }
            open.incrementAndGet();
            Connection connection = (Connection) result;
            return proxy(Connection.class, connection, (method, connectionCall) -> {
                if (method.equals("commit") && failOnCommit) {
                    throw new SQLException("commit failed");
                }
                if (method.equals("close")) {
                    open.decrementAndGet();
                    autoCommitOnClose.add(connection.getAutoCommit());
                }
                return connectionCall.run();
            });
        });
    }

    private interface Call {
        Object run() throws Throwable;
    }

    private interface Handler {
        Object handle(String method, Call call) throws Throwable;
    }

    private static <T> T proxy(Class<T> type, Object target, Handler handler) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (self, method, args) -> handler.handle(method.getName(), () -> {
                    try {
                        return method.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                })));
    }
}
