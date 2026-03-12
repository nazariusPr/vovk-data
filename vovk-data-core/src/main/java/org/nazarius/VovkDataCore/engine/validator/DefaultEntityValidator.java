package org.nazarius.VovkDataCore.engine.validator;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.UUID;
import java.util.regex.Pattern;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.metadata.ValidationMetadata;

// TO DO : improve this
public class DefaultEntityValidator implements EntityValidator {
    @Override
    public <T> ValidationResult validate(T entity, TableMetadata<T> metadata) {
        for (ColumnMetadata column : metadata.getColumns().values()) {
            ValidationMetadata validation = column.getValidationMetadata();
            if (validation == null) {
                continue;
            }

            Object value = column.getValue(entity);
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

        // Numeric validations
        if (value instanceof Number numVal) {
            double doubleVal = numVal.doubleValue();
            if (v.getMin() != null && doubleVal < v.getMin()) {
                return "must be at least " + v.getMin();
            }
            if (v.getMax() != null && doubleVal > v.getMax()) {
                return "must be at most " + v.getMax();
            }
            if (v.isPositive() && doubleVal <= 0) {
                return "must be positive";
            }
            if (v.isNegative() && doubleVal >= 0) {
                return "must be negative";
            }
        }

        // Temporal validations (java.time types)
        if (value instanceof Temporal temporalVal) {
            Instant instantVal;

            try {
                switch (temporalVal) {
                    case Instant i -> instantVal = i;
                    case LocalDateTime ldt -> instantVal =
                            ldt.atZone(ZoneId.systemDefault()).toInstant();
                    case LocalDate ld -> instantVal =
                            ld.atStartOfDay(ZoneId.systemDefault()).toInstant();
                    case ZonedDateTime zdt -> instantVal = zdt.toInstant();
                    default -> {
                        return "unsupported temporal type: "
                                + temporalVal.getClass().getSimpleName();
                    }
                }
            } catch (Exception e) {
                return "invalid temporal value";
            }

            Instant now = Instant.now();

            if (v.isPast() && !instantVal.isBefore(now)) {
                return "must be in the past";
            }
            if (v.isFuture() && !instantVal.isAfter(now)) {
                return "must be in the future";
            }
        }

        return null;
    }

    private boolean isValidEmail(String s) {
        return s.matches("^[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,6}$");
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

    private boolean isValidUuid(String s) {
        try {
            UUID.fromString(s);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
