package org.nazarius.VovkDataCore.engine.validator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.fixtures.TestUser;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class DefaultEntityValidatorTest {

    private DefaultEntityValidator validator;
    private TableMetadata<TestUser> metadata;

    @BeforeEach
    void setUp() {
        validator = new DefaultEntityValidator();
        metadata = DefaultEntityScanner.scanStatic(TestUser.class);
    }

    static class Edge {
        @Validate(max = 9007199254740992L)
        Long big;

        @Validate(positive = true)
        Double ratio;

        @Validate(notNull = true)
        OffsetDateTime seenAt;

        @Validate(past = true)
        OffsetDateTime created;

        @Validate(past = true)
        LocalDate born;

        @Validate(future = true)
        Date expires;

        @Validate(email = true)
        String email;

        @Validate(uuid = true)
        String token;
    }

    private boolean accepts(Consumer<Edge> change) {
        Edge edge = new Edge();
        edge.seenAt = OffsetDateTime.now();
        change.accept(edge);
        return validator
                .validate(edge, DefaultEntityScanner.scanStatic(Edge.class))
                .isValid();
    }

    @Test
    void comparesNumbersExactly() {
        assertTrue(accepts(e -> e.big = 9007199254740992L));
        assertFalse(accepts(e -> e.big = 9007199254740993L));
        assertFalse(accepts(e -> e.ratio = Double.NaN));
    }

    @Test
    void checksTimeConstraintsForCommonTypes() {
        assertTrue(accepts(e -> {}));
        assertTrue(accepts(e -> e.created = OffsetDateTime.now().minusDays(1)));
        assertFalse(accepts(e -> e.created = OffsetDateTime.now().plusDays(1)));
        assertFalse(accepts(e -> e.born = LocalDate.now()));
        assertTrue(accepts(e -> e.born = LocalDate.now().minusDays(1)));
        assertFalse(accepts(e -> e.expires = new Date(0)));
        assertFalse(accepts(e -> e.expires = java.sql.Date.valueOf("2000-01-01")));
    }

    @Test
    void checksStringFormats() {
        assertTrue(accepts(e -> e.email = "a@example.technology"));
        assertTrue(accepts(e -> e.token = "123e4567-e89b-12d3-a456-426614174000"));
        assertFalse(accepts(e -> e.token = "1-1-1-1-1"));
    }

    @Test
    void validEntityPasses() {
        TestUser user = new TestUser(1L, "Alice", "alice@example.com", 25);

        ValidationResult result = validator.validate(user, metadata);

        assertTrue(result.isValid());
    }

    @Test
    void missingRequiredFieldFails() {
        TestUser user = new TestUser(1L, null, "alice@example.com", 25);

        ValidationResult result = validator.validate(user, metadata);

        assertFalse(result.isValid());
        assertTrue(result.getMessage().contains("name"));
    }

    @Test
    void invalidEmailFails() {
        TestUser user = new TestUser(1L, "Alice", "not-an-email", 25);

        ValidationResult result = validator.validate(user, metadata);

        assertFalse(result.isValid());
        assertTrue(result.getMessage().contains("email"));
    }

    @Test
    void nonPositiveAgeFails() {
        TestUser user = new TestUser(1L, "Alice", "alice@example.com", 0);

        ValidationResult result = validator.validate(user, metadata);

        assertFalse(result.isValid());
        assertTrue(result.getMessage().contains("age"));
    }
}
