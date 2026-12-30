package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortDirection;
import org.nazarius.VovkDataCore.utils.SortField;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class DefaultInMemoryEntityManagerTest {

    public static class Token {
        static final String KIND = "not a column";

        @PrimaryKey(strategy = GenerationType.UUID)
        private UUID id;

        private String label;
        private transient String scratch;

        public Token() {}

        Token(String label) {
            this.label = label;
        }
    }

    public static class Counter {
        @PrimaryKey
        private Long id;
    }

    private final DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(new InMemoryStorage());

    @Test
    void concurrentSavesAssignUniqueIds() throws Exception {
        manager.register(Counter.class);

        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> saves = IntStream.range(0, 2000)
                    .mapToObj(i -> executor.submit(() -> manager.save(new Counter(), Counter.class)))
                    .toList();
            for (Future<Integer> save : saves) {
                save.get();
            }
        } finally {
            executor.shutdown();
        }

        List<Counter> all = manager.findAll(Counter.class);
        assertEquals(2000, all.size());
        assertEquals(2000, all.stream().map(c -> c.id).distinct().count());
    }

    @Test
    void readPageAppliesSort() {
        manager.register(Token.class);
        manager.saveAll(List.of(new Token("b"), new Token("c"), new Token("a")), Token.class);
        var byLabelDesc = List.of(new SortField("label", SortDirection.DESC));

        Page<Token> page = manager.readPage(new Pageable(0, 2, byLabelDesc), Token.class);

        assertEquals(
                List.of("c", "b"), page.getElems().stream().map(t -> t.label).toList());
    }

    @Test
    void storesUuidKeysAndIgnoresStaticAndTransientFields() {
        manager.register(Token.class);
        Token first = new Token("a");
        first.scratch = "not stored";
        manager.save(first, Token.class);
        manager.save(new Token("b"), Token.class);

        Token loaded =
                manager.query(Token.class).where(eq("id", first.id.toString())).first();

        assertNotNull(loaded);
        assertEquals("a", loaded.label);
        assertNull(loaded.scratch);
    }

    @Test
    void deletesAndFetchesByPredicate() {
        manager.register(Token.class);
        manager.saveAll(List.of(new Token("a"), new Token("b"), new Token("b")), Token.class);
        Token cached = manager.query(Token.class).where(eq("label", "b")).first();
        manager.findById(cached.id, Token.class);

        Row row = manager.fetchRow(token -> token.label.equals("a"), Token.class);
        row.put("label", "changed outside");
        assertNull(manager.fetchRow(token -> token.label.equals("changed outside"), Token.class));

        assertEquals(2, manager.deleteWhere(token -> token.label.equals("b"), Token.class));
        assertNull(manager.findById(cached.id, Token.class));
        assertEquals(1, manager.findAll(Token.class).size());
        assertEquals(0, manager.deleteWhere(token -> false, Token.class));
    }

    @Test
    void pagesQueryResults() {
        manager.register(Token.class);
        manager.saveAll(List.of(new Token("a"), new Token("b"), new Token("c")), Token.class);

        Page<Token> page = manager.query(Token.class).page(new Pageable(1, 2));

        assertEquals(1, page.getElems().size());
        assertEquals(3, page.getTotalElems());
        assertEquals(2, page.getTotalPages());
    }
}
