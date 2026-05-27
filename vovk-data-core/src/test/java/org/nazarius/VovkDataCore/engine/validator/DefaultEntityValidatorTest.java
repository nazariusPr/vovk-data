package org.nazarius.VovkDataCore.engine.validator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
