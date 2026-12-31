package org.nazarius.VovkDataCore.utils;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public class GeneralUtils {
    private GeneralUtils() {}

    public static boolean isValidUUID(Object uuidString) {
        if (!(uuidString instanceof String)) {
            return false;
        }
        try {
            UUID.fromString((String) uuidString);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** A primitive field cannot hold null, so a value missing from a file becomes the type's default */
    public static Object defaultIfPrimitive(Object value, Class<?> type) {
        if (value != null || !type.isPrimitive()) {
            return value;
        }
        return Array.get(Array.newInstance(type, 1), 0);
    }

    /** The type itself, or the class of its values if it is primitive */
    public static Class<?> boxed(Class<?> type) {
        return type.isPrimitive() ? defaultIfPrimitive(null, type).getClass() : type;
    }

    /** The value in a form that is equal whenever a database would find it equal */
    public static Object toEqualityKey(Object value) {
        return switch (value) {
            case null -> null;
            case BigDecimal number -> number.stripTrailingZeros();
            case byte[] bytes -> ByteBuffer.wrap(bytes);
            default -> value;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object convertValue(Object value, Class<?> targetType) {
        if (value == null) {
            return null;
        }

        // Direct assignable
        if (targetType.isInstance(value)) {
            return value;
        }

        if (value instanceof String str) {
            str = str.trim();

            if (str.isEmpty()) {
                return null;
            }

            if (targetType == String.class) {
                return str;
            }
            if (targetType == Integer.class || targetType == int.class) {
                return Integer.parseInt(str);
            }
            if (targetType == Long.class || targetType == long.class) {
                return Long.parseLong(str);
            }
            if (targetType == Double.class || targetType == double.class) {
                return Double.parseDouble(str);
            }
            if (targetType == Float.class || targetType == float.class) {
                return Float.parseFloat(str);
            }
            if (targetType == Short.class || targetType == short.class) {
                return Short.parseShort(str);
            }
            if (targetType == Byte.class || targetType == byte.class) {
                return Byte.parseByte(str);
            }
            if (targetType == Boolean.class || targetType == boolean.class) {
                return Boolean.parseBoolean(str);
            }
            if (targetType == BigDecimal.class) {
                return new BigDecimal(str);
            }
            if (targetType == BigInteger.class) {
                return new BigInteger(str);
            }
            if (targetType == UUID.class) {
                return UUID.fromString(str);
            }

            // Date parsing
            if (targetType == LocalDate.class) {
                return LocalDate.parse(str);
            }
            if (targetType == LocalDateTime.class) {
                return LocalDateTime.parse(str);
            }
            if (targetType == Instant.class) {
                return Instant.parse(str);
            }

            if (targetType.isEnum()) {
                return Enum.valueOf((Class<? extends Enum>) targetType, str);
            }
        }

        if (value instanceof Number number) {
            if (targetType == Integer.class || targetType == int.class) {
                return number.intValue();
            }
            if (targetType == Long.class || targetType == long.class) {
                return number.longValue();
            }
            if (targetType == Double.class || targetType == double.class) {
                return number.doubleValue();
            }
            if (targetType == Float.class || targetType == float.class) {
                return number.floatValue();
            }
            if (targetType == Short.class || targetType == short.class) {
                return number.shortValue();
            }
            if (targetType == Byte.class || targetType == byte.class) {
                return number.byteValue();
            }
            if (targetType == BigDecimal.class) {
                return new BigDecimal(number.toString());
            }
            if (targetType == BigInteger.class) {
                return new BigDecimal(number.toString()).toBigInteger();
            }
            // Oracle has no boolean columns, so they are stored as 0 and 1
            if (targetType == Boolean.class || targetType == boolean.class) {
                return number.doubleValue() != 0;
            }
        }

        if (value instanceof OffsetDateTime dateTime && targetType == Instant.class) {
            return dateTime.toInstant();
        }

        // SQL Date → Java Time
        if (value instanceof Date sqlDate) {
            if (targetType == LocalDate.class) {
                return sqlDate.toLocalDate();
            }
            if (targetType == LocalDateTime.class) {
                return sqlDate.toLocalDate().atStartOfDay();
            }
            if (targetType == java.util.Date.class) {
                return new java.util.Date(sqlDate.getTime());
            }
        }

        // SQL Timestamp → Java Time
        if (value instanceof Timestamp ts) {
            if (targetType == LocalDateTime.class) {
                return ts.toLocalDateTime();
            }
            if (targetType == LocalDate.class) {
                return ts.toLocalDateTime().toLocalDate();
            }
            if (targetType == Instant.class) {
                return ts.toInstant();
            }
            if (targetType == java.util.Date.class) {
                return new java.util.Date(ts.getTime());
            }
        }

        // util.Date → Java Time
        if (value instanceof java.util.Date date) {
            if (targetType == LocalDate.class) {
                return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            if (targetType == LocalDateTime.class) {
                return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            }
            if (targetType == Instant.class) {
                return date.toInstant();
            }
        }

        if (targetType.isEnum() && value instanceof Enum<?> e) {
            return Enum.valueOf((Class<? extends Enum>) targetType, e.name());
        }

        return value;
    }
}
