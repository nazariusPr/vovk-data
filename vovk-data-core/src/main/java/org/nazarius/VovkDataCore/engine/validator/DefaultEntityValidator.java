package org.nazarius.VovkDataCore.engine.validator;

import java.math.BigDecimal;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.Date;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.metadata.ValidationMetadata;

public class DefaultEntityValidator implements EntityValidator {
    private static final Pattern UUID_FORMAT = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    @Override
    public <T> ValidationResult validate(T entity, TableMetadata<T> metadata) {
        return validate(metadata, column -> column.getValue(entity));
    }

    /** Checks the values that an entity would get from a row */
    public ValidationResult validateRow(Row row, TableMetadata<?> metadata) {
        return validate(metadata, column -> column.read(row));
    }

    private ValidationResult validate(TableMetadata<?> metadata, Function<ColumnMetadata, Object> values) {
        for (ColumnMetadata column : metadata.getColumns().values()) {
            ValidationMetadata validation = column.getValidationMetadata();
            if (validation == null) {
                continue;
            }

            Object value = values.apply(column);
            String fieldName = column.getField().getName();

            String errorMessage = validateValue(value, validation);
            if (errorMessage != null) {
                return ValidationResult.failure("Field '" + fieldName + "': " + errorMessage);
            }
        }
        return ValidationResult.success();
    }

    private String validateValue(Object value, ValidationMetadata v) {
        // Presence checks
        if (v.isNotNull() && value == null) {
            return "must not be null";
        }
        if (value == null) {
            // value is null and not required, skip other checks
            return null;
        }

        // String validations
        if (value instanceof String strVal) {
            if (v.isNotEmpty() && strVal.isEmpty()) {
                return "must not be empty";
            }
            if (v.isNotBlank() && strVal.trim().isEmpty()) {
                return "must not be blank";
            }
            if (v.getMinLength() != null && strVal.length() < v.getMinLength()) {
                return "length must be at least " + v.getMinLength();
            }
            if (v.getMaxLength() != null && strVal.length() > v.getMaxLength()) {
                return "length must be at most " + v.getMaxLength();
            }
            if (v.getPattern() != null && !v.getPattern().isBlank()) {
                if (!Pattern.matches(v.getPattern(), strVal)) {
                    return "must match pattern: " + v.getPattern();
                }
            }
            if (v.isEmail() && !isValidEmail(strVal)) {
                return "must be a valid email";
            }
            if (v.isUrl() && !isValidUrl(strVal)) {
                return "must be a valid URL";
            }
            if (v.isUuid() && !isValidUuid(strVal)) {
                return "must be a valid UUID";
            }
        }

        if (value instanceof Number number) {
            String error = validateNumber(number, v);
            if (error != null) {
                return error;
            }
        }

        if (v.isPast() || v.isFuture()) {
            return validateTime(value, v);
        }

        return null;
    }

    private String validateNumber(Number number, ValidationMetadata v) {
        if (v.getMin() == null && v.getMax() == null && !v.isPositive() && !v.isNegative()) {
            return null;
        }

        BigDecimal exact;
        try {
            // Through the string form, since a double cannot hold every long or BigDecimal
            exact = new BigDecimal(number.toString());
        } catch (NumberFormatException e) {
            return "must be a finite number";
        }

        if (v.getMin() != null && exact.compareTo(BigDecimal.valueOf(v.getMin())) < 0) {
            return "must be at least " + v.getMin();
        }
        if (v.getMax() != null && exact.compareTo(BigDecimal.valueOf(v.getMax())) > 0) {
            return "must be at most " + v.getMax();
        }
        if (v.isPositive() && exact.signum() <= 0) {
            return "must be positive";
        }
        if (v.isNegative() && exact.signum() >= 0) {
            return "must be negative";
        }
        return null;
    }

    private String validateTime(Object value, ValidationMetadata v) {
        // Negative: before now, positive: after now
        int comparedToNow;

        switch (value) {
            case Instant instant -> comparedToNow = instant.compareTo(Instant.now());
            case LocalDateTime dateTime -> comparedToNow = dateTime.compareTo(LocalDateTime.now());
                // A date has no time of day, so today is neither past nor future
            case LocalDate date -> comparedToNow = date.compareTo(LocalDate.now());
            case ZonedDateTime zoned -> comparedToNow = zoned.toInstant().compareTo(Instant.now());
            case OffsetDateTime offset -> comparedToNow = offset.toInstant().compareTo(Instant.now());
                // getTime() works for java.sql.Date as well, where toInstant() throws
            case Date date -> comparedToNow = Long.compare(date.getTime(), System.currentTimeMillis());
            case Temporal temporal -> {
                return "unsupported temporal type: " + temporal.getClass().getSimpleName();
            }
            default -> {
                return null;
            }
        }

        if (v.isPast() && comparedToNow >= 0) {
            return "must be in the past";
        }
        if (v.isFuture() && comparedToNow <= 0) {
            return "must be in the future";
        }
        return null;
    }

    private boolean isValidEmail(String s) {
        return s.matches("^[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,63}$");
    }

    private boolean isValidUrl(String s) {
        try {
            URI uri = new URI(s);

            if (uri.getScheme() == null || uri.getHost() == null) {
                return false;
            }

            String scheme = uri.getScheme().toLowerCase();
            if (!scheme.equals("http") && !scheme.equals("https")) {
                return false;
            }

            uri.toURL(); // final sanity check
            return true;
        } catch (URISyntaxException | MalformedURLException e) {
            return false;
        }
    }

    // UUID.fromString also accepts shortened groups such as "1-1-1-1-1"
    private boolean isValidUuid(String s) {
        return UUID_FORMAT.matcher(s).matches();
    }
}
