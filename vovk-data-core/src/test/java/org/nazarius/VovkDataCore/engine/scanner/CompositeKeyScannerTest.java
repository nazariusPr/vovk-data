package org.nazarius.VovkDataCore.engine.scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.JoinColumn;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.MapsId;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class CompositeKeyScannerTest {

    record Id(@Column(name = "owner_id") Long ownerId, int position) {}

    static class Owner {
        @PrimaryKey
        private Long id;
    }

    static class Valid {
        @EmbeddedId
        private Id id;

        private String name;

        @ManyToOne
        @MapsId("ownerId")
        @JoinColumn(name = "OWNER_ID")
        private Owner owner;
    }

    static class TwoPrimaryKeys {
        @PrimaryKey
        private Long a;

        @PrimaryKey
        private Long b;
    }

    static class BothKinds {
        @PrimaryKey
        private Long a;

        @EmbeddedId
        private Id id;
    }

    static class NoEquals {
        private Long a;
    }

    static class KeyWithoutEquals {
        @EmbeddedId
        private NoEquals id;
    }

    static class SameColumnWithoutMapsId {
        @EmbeddedId
        private Id id;

        @ManyToOne
        private Owner owner;
    }

    static class UnknownPart {
        @EmbeddedId
        private Id id;

        @ManyToOne
        @MapsId("nothing")
        private Owner owner;
    }

    static class OtherJoinColumn {
        @EmbeddedId
        private Id id;

        @ManyToOne
        @MapsId("ownerId")
        @JoinColumn(name = "other")
        private Owner owner;
    }

    static class MapsIdWithoutKey {
        @PrimaryKey
        private Long id;

        @ManyToOne
        @MapsId("ownerId")
        private Owner owner;
    }

    static class RefersToComposite {
        @PrimaryKey
        private Long id;

        @ManyToOne
        private Valid target;
    }

    private static <T> TableMetadata<T> scan(Class<T> clazz) {
        return DefaultEntityScanner.getInstance().scan(clazz);
    }

    @Test
    void partsBecomeColumns() {
        TableMetadata<Valid> metadata = scan(Valid.class);

        assertEquals(
                List.of("id.ownerId", "id.position", "name"),
                List.copyOf(metadata.getColumns().keySet()));
        CompositeKeyMetadata key = assertInstanceOf(CompositeKeyMetadata.class, metadata.getPrimaryKey());
        assertEquals(List.of("owner_id", "position"), key.getColumnNames());
        assertEquals(
                key.getParts().getFirst(),
                metadata.getRelations().getFirst().getJoinColumn().getKeyPart());
    }

    @Test
    void rowIdIsTheWholeKeyOrNothing() {
        TableMetadata<Valid> metadata = scan(Valid.class);

        assertEquals(
                new Id(1L, 2),
                DataRow.of(metadata, new LinkedHashMap<>(Map.of("OWNER_ID", 1, "position", "2")))
                        .getId());
        assertNull(DataRow.of(metadata, new LinkedHashMap<>(Map.of("owner_id", 1L)))
                .getId());
    }

    @Test
    void mistakesInMappingAreReported() {
        for (Class<?> clazz : List.of(
                TwoPrimaryKeys.class,
                BothKinds.class,
                KeyWithoutEquals.class,
                SameColumnWithoutMapsId.class,
                UnknownPart.class,
                OtherJoinColumn.class,
                MapsIdWithoutKey.class,
                RefersToComposite.class)) {
            assertThrows(IllegalStateException.class, () -> scan(clazz), clazz.getSimpleName());
        }
    }
}
