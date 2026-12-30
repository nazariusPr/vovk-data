package org.nazarius.VovkDataCore.engine.relation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.JoinColumn;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class OneToManyMappingTest {

    public static class Shelf {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "shelf")
        private Set<Book> books;
    }

    public static class Book {
        @PrimaryKey
        private Long id;

        @ManyToOne
        private Shelf shelf;

        @OneToOne
        private Shelf favouriteOf;
    }

    public static class MappedByOneToOne {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "favouriteOf")
        private List<Book> books;
    }

    public static class RawCollection {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "shelf")
        @SuppressWarnings("rawtypes")
        private List books;
    }

    public static class ConcreteCollection {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "shelf")
        private ArrayList<Book> books;
    }

    public static class ColumnOnWrongSide {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "shelf")
        @JoinColumn(name = "shelf_id")
        private List<Book> books;
    }

    public static class TwoTypes {
        @PrimaryKey
        private Long id;

        @OneToOne
        @ManyToOne
        private Shelf shelf;
    }

    private static <T> TableMetadata<T> scan(Class<T> clazz) {
        return DefaultEntityScanner.getInstance().scan(clazz);
    }

    @Test
    void readsBothSides() {
        RelationMetadata books = scan(Shelf.class).getRelations().getFirst();
        RelationMetadata shelf = scan(Book.class).getRelations().getFirst();

        assertEquals(List.of("id"), List.copyOf(scan(Shelf.class).getColumns().keySet()));
        assertEquals("shelf_id", shelf.getJoinColumn().getColumnName());
        assertFalse(shelf.getJoinColumn().isUnique());
        assertTrue(books.isCollection());
        assertTrue(books.isLazy());
        assertFalse(shelf.isLazy());
        assertSame(shelf, books.getOppositeSide());
        assertSame(books, shelf.getOppositeSide());
    }

    @Test
    void mistakesInMappingAreReported() {
        RelationMetadata wrong = scan(MappedByOneToOne.class).getRelations().getFirst();
        assertThrows(IllegalStateException.class, wrong::getOppositeSide);

        for (Class<?> clazz :
                List.of(RawCollection.class, ConcreteCollection.class, ColumnOnWrongSide.class, TwoTypes.class)) {
            assertThrows(IllegalStateException.class, () -> scan(clazz), clazz.getSimpleName());
        }
    }
}
