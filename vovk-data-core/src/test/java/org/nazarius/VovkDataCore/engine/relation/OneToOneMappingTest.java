package org.nazarius.VovkDataCore.engine.relation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.JoinColumn;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class OneToOneMappingTest {

    public static class User {
        @PrimaryKey
        private Long id;

        @OneToOne
        private Card card;

        @OneToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "desk")
        private Desk desk;
    }

    public static class Card {
        @PrimaryKey
        @Column(name = "card_no")
        private Integer number;

        @OneToOne(mappedBy = "card")
        private User user;
    }

    public static class Desk {
        @PrimaryKey
        private Long id;

        private String room;

        Long getId() {
            return id;
        }

        String getRoom() {
            return room;
        }

        @Override
        public String toString() {
            return "Desk in " + room;
        }
    }

    public static class WrongMappedBy {
        @PrimaryKey
        private Long id;

        @OneToOne(mappedBy = "nothing")
        private Card card;
    }

    public static class NoKey {
        private String name;
    }

    public static class RefersToNoKey {
        @PrimaryKey
        private Long id;

        @OneToOne
        private NoKey target;
    }

    public static class DuplicateColumn {
        @PrimaryKey
        private Long id;

        private Long desk_id;

        @OneToOne
        private Desk desk;
    }

    public static final class FinalTarget {
        @PrimaryKey
        private Long id;
    }

    public static class RefersToFinal {
        @PrimaryKey
        private Long id;

        @OneToOne(fetch = FetchType.LAZY)
        private FinalTarget target;
    }

    private static <T> TableMetadata<T> scan(Class<T> clazz) {
        return DefaultEntityScanner.getInstance().scan(clazz);
    }

    private static Row row(Object id, Map<String, Object> values) {
        return new DataRow(id, new LinkedHashMap<>(values));
    }

    @Test
    void joinColumnsUseHibernateDefaults() {
        TableMetadata<User> metadata = scan(User.class);

        assertEquals("card_card_no", metadata.getColumns().get("card").getColumnName());
        assertEquals(Integer.class, metadata.getColumns().get("card").getType());
        assertEquals("desk", metadata.getColumns().get("desk").getColumnName());

        RelationMetadata card = metadata.getRelations().getFirst();
        assertFalse(card.isLazy());
        assertFalse(card.cascades(CascadeType.PERSIST));
        assertTrue(card.isOwner());
        assertEquals("Card.user", card.getOppositeSide().toString());
    }

    @Test
    void inverseSideHasNoColumn() {
        assertEquals(
                List.of("number"), List.copyOf(scan(Card.class).getColumns().keySet()));
    }

    @Test
    void mistakesInMappingAreReported() {
        RelationMetadata wrong = scan(WrongMappedBy.class).getRelations().getFirst();
        assertThrows(IllegalStateException.class, wrong::getOppositeSide);
        assertThrows(IllegalStateException.class, () -> scan(RefersToNoKey.class));
        assertThrows(IllegalStateException.class, () -> scan(DuplicateColumn.class));
    }

    @Test
    void mapsEagerAndLazyEntities() {
        var mapper = new RelationalEntityMapper(
                new DefaultEntityMapper(),
                (metadata, columns, column, values) -> metadata.getClazz() == Card.class
                        ? List.of(row(5, Map.of("card_no", 5)))
                        : List.of(row(7L, Map.of("id", 7L, "room", "12"))));

        User user = mapper.mapToEntity(row(1L, Map.of("id", 1L, "card_card_no", 5, "desk", 7L)), scan(User.class));

        assertEquals(5, user.card.number);
        assertSame(user, user.card.user);

        assertEquals(7L, user.desk.getId());
        assertFalse(LazyEntities.isLoaded(user.desk));
        assertNull(user.desk.room);
        assertEquals("Desk in 12", user.desk.toString());
        assertEquals("12", LazyEntities.unwrap(user.desk).room);

        Row back = mapper.mapToRow(user, scan(User.class));
        assertEquals(5, back.get("card_card_no"));
        assertEquals(7L, back.get("desk"));
    }

    @Test
    void finalClassCannotBeLazy() {
        var mapper =
                new RelationalEntityMapper(new DefaultEntityMapper(), (metadata, columns, column, values) -> List.of());
        Row row = row(1L, Map.of("id", 1L, "target_id", 2L));

        assertThrows(IllegalStateException.class, () -> mapper.mapToEntity(row, scan(RefersToFinal.class)));
    }
}
