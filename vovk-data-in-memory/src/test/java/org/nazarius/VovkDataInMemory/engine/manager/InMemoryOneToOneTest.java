package org.nazarius.VovkDataInMemory.engine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.nazarius.VovkDataCore.dsl.Conditions.eq;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemoryOneToOneTest {

    public static class Account {
        @PrimaryKey
        private Long id;

        private String name;

        @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
        private Profile profile;

        public Account() {}

        Account(String name, Profile profile) {
            this.name = name;
            this.profile = profile;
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

        public String getBio() {
            return bio;
        }

        public void setBio(String bio) {
            this.bio = bio;
        }
    }

    private final DefaultInMemoryEntityManager manager = new DefaultInMemoryEntityManager(new InMemoryStorage());

    @BeforeEach
    void register() {
        manager.register(Profile.class);
        manager.register(Account.class);
    }

    private Account savedAccount(String name) {
        Account account = new Account(name, new Profile(name + " bio"));
        assertEquals(1, manager.save(account, Account.class));
        assertNotNull(account.profile.id);
        return account;
    }

    @Test
    void loadsBothSides() {
        Account saved = savedAccount("a");

        Account loaded = manager.findById(saved.id, Account.class);
        assertFalse(LazyEntities.isLoaded(loaded.profile));
        assertEquals("a bio", loaded.profile.getBio());

        Profile profile = manager.findById(saved.profile.id, Profile.class);
        assertEquals("a", profile.account.name);
        assertSame(profile, profile.account.profile);
        assertEquals(
                1,
                manager.query(Account.class)
                        .where(eq("profile_id", saved.profile.id))
                        .count());
    }

    @Test
    void updateCascades() {
        Account saved = savedAccount("a");
        Account loaded = manager.findById(saved.id, Account.class);
        loaded.profile.setBio("changed");

        assertEquals(1, manager.update(loaded, Account.class));

        assertEquals("changed", manager.findById(saved.profile.id, Profile.class).bio);
    }

    @Test
    void everyDeleteCascades() {
        List<Account> saved =
                List.of("a", "b", "c", "d").stream().map(this::savedAccount).toList();

        assertEquals(1, manager.deleteById(saved.get(0).id, Account.class));
        assertEquals(3, manager.findAll(Profile.class).size());
        assertEquals(1, manager.delete(saved.get(1), Account.class));
        assertEquals(2, manager.findAll(Profile.class).size());
        assertEquals(1, manager.query(Account.class).where(eq("name", "c")).delete());
        assertEquals(1, manager.findAll(Profile.class).size());
        assertEquals(1, manager.deleteAll(Account.class));
        assertTrue(manager.findAll(Profile.class).isEmpty());
    }

    @Test
    void danglingReferenceIsReportedOnUse() {
        Account saved = savedAccount("a");
        manager.deleteById(saved.profile.id, Profile.class);

        Account loaded = manager.findById(saved.id, Account.class);

        assertThrows(IllegalStateException.class, () -> loaded.profile.getBio());
    }
}
