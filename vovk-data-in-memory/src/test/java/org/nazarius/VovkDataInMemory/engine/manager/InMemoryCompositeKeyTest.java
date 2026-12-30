package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.MapsId;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemoryCompositeKeyTest {

    // A class instead of a record, and one that can be changed after saving
    public static class SeatId {
        private Long planeId;
        private int row;

        public SeatId() {}

        SeatId(Long planeId, int row) {
            this.planeId = planeId;
            this.row = row;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof SeatId id && Objects.equals(planeId, id.planeId) && row == id.row;
        }

        @Override
        public int hashCode() {
            return Objects.hash(planeId, row);
        }
    }

    public static class Plane {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "plane", cascade = CascadeType.ALL)
        private List<Seat> seats = new ArrayList<>();
    }

    public static class Seat {
        @EmbeddedId
        private SeatId id;

        private String passenger;

        @ManyToOne
        @MapsId("planeId")
        private Plane plane;

        public Seat() {}

        Seat(Plane plane, int row, String passenger) {
            this.id = new SeatId(null, row);
            this.plane = plane;
            this.passenger = passenger;
        }
    }

    private final DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(new InMemoryStorage());
    private final Plane plane = new Plane();

    @BeforeEach
    void savePlane() {
        manager.register(Plane.class);
        manager.register(Seat.class);
        plane.seats.add(new Seat(plane, 1, "ann"));
        plane.seats.add(new Seat(plane, 2, "bob"));
        manager.save(plane, Plane.class);
    }

    @Test
    void findsUpdatesAndDeletesByKey() {
        Seat seat = manager.findById(new SeatId(plane.id, 2), Seat.class);
        assertEquals("bob", seat.passenger);
        assertEquals(plane.id, seat.plane.id);

        seat.passenger = "new";
        assertEquals(1, manager.update(seat, Seat.class));
        assertEquals("new", manager.findById(new SeatId(plane.id, 2), Seat.class).passenger);
        assertEquals("ann", manager.findById(new SeatId(plane.id, 1), Seat.class).passenger);

        assertThrows(IllegalStateException.class, () -> manager.save(seat, Seat.class));
        assertEquals(1, manager.query(Seat.class).where(eq("row", 1)).delete());
        assertEquals(1, manager.delete(seat, Seat.class));
        assertTrue(manager.findAll(Seat.class).isEmpty());
    }

    @Test
    void changingAKeyObjectDoesNotAffectWhatIsStored() {
        plane.seats.getFirst().id.row = 99;

        assertNotNull(manager.findById(new SeatId(plane.id, 1), Seat.class));
        assertNull(manager.findById(new SeatId(plane.id, 99), Seat.class));
    }

    @Test
    void cascadesFromTheParent() {
        assertEquals(2, manager.findById(plane.id, Plane.class).seats.size());

        manager.deleteById(plane.id, Plane.class);

        assertTrue(manager.findAll(Seat.class).isEmpty());
    }
}
