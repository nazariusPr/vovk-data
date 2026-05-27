package org.nazarius.VovkDataCore.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GeneralUtilsTest {

    @Test
    void isValidUUID() {
        assertTrue(GeneralUtils.isValidUUID("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(GeneralUtils.isValidUUID("not-a-uuid"));
        assertFalse(GeneralUtils.isValidUUID(123));
        assertFalse(GeneralUtils.isValidUUID(null));
    }

    @Test
    void convertNullReturnsNull() {
        assertNull(GeneralUtils.convertValue(null, String.class));
    }

    @Test
    void convertStringToPrimitives() {
        assertEquals(42, GeneralUtils.convertValue("42", int.class));
        assertEquals(42L, GeneralUtils.convertValue("42", long.class));
        assertEquals(3.5, GeneralUtils.convertValue("3.5", double.class));
        assertEquals(true, GeneralUtils.convertValue("true", boolean.class));
        assertEquals(
                UUID.fromString("550e8400-e29b-41d4-a716-446655440000"),
                GeneralUtils.convertValue("550e8400-e29b-41d4-a716-446655440000", UUID.class));
    }

    @Test
    void convertEmptyStringToNull() {
        assertNull(GeneralUtils.convertValue("  ", Integer.class));
    }

    @Test
    void convertNumberToSmallerType() {
        assertEquals(7, GeneralUtils.convertValue(7L, int.class));
        assertEquals(2.5f, GeneralUtils.convertValue(2.5d, float.class));
    }

    @Test
    void convertSqlDateAndTimestamp() {
        LocalDate date = LocalDate.of(2024, 1, 15);
        assertEquals(date, GeneralUtils.convertValue(Date.valueOf(date), LocalDate.class));

        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 15, 10, 30);
        Timestamp ts = Timestamp.valueOf(dateTime);
        assertEquals(dateTime, GeneralUtils.convertValue(ts, LocalDateTime.class));
        assertEquals(date, GeneralUtils.convertValue(ts, LocalDate.class));
    }

    @Test
    void convertAssignableValueUnchanged() {
        String value = "hello";
        assertEquals(value, GeneralUtils.convertValue(value, String.class));
    }

    @Test
    void convertStringToTemporalTypes() {
        assertEquals(LocalDate.parse("2024-01-15"), GeneralUtils.convertValue("2024-01-15", LocalDate.class));
        assertEquals(
                LocalDateTime.parse("2024-01-15T10:30:00"),
                GeneralUtils.convertValue("2024-01-15T10:30:00", LocalDateTime.class));
        assertEquals(
                Instant.parse("2024-01-15T10:30:00Z"),
                GeneralUtils.convertValue("2024-01-15T10:30:00Z", Instant.class));
    }
}
