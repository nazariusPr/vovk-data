package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemorySchemaTest {

    @Entity(name = "shops")
    public static class Shop {
        @PrimaryKey
        private Long id;

        @OneToMany(mappedBy = "shop", cascade = CascadeType.ALL)
        private List<Sale> sales = new ArrayList<>();
    }

    @Entity(name = "sales")
    public static class Sale {
        @PrimaryKey
        private Long id;

        private int quantity;

        @ManyToOne
        private Shop shop;
    }

    private final InMemoryStorage storage = new InMemoryStorage();

    @ParameterizedTest
    @EnumSource(names = {"CREATE_MISSING", "UPDATE"})
    void tablesAreCreatedOnFirstUse(SchemaMode mode) {
        DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(storage, mode);
        assertTrue(manager.findAll(Shop.class).isEmpty());

        Shop shop = new Shop();
        Sale sale = new Sale();
        sale.quantity = 3;
        sale.shop = shop;
        shop.sales.add(sale);
        assertEquals(1, manager.save(shop, Shop.class));

        // Another manager finds the same tables instead of replacing them
        DefaultInMemoryEntityManager other = new DefaultInMemoryEntityManager(storage, mode);
        assertEquals(3, other.findById(shop.id, Shop.class).sales.getFirst().quantity);
        assertEquals(1, other.deleteAll(Shop.class));
        assertEquals(0, manager.query(Sale.class).count());
    }

    @Test
    void tablesHaveToBeRegisteredByDefault() {
        DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(storage);

        assertThrows(IllegalStateException.class, () -> manager.findAll(Shop.class));
        assertThrows(IllegalStateException.class, () -> manager.save(new Shop(), Shop.class));
        assertFalse(storage.hasTable("shops"));
    }
}
