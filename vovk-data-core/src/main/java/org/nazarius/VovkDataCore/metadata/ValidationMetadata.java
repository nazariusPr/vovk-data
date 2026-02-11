package org.nazarius.VovkDataCore.metadata;

public class ValidationMetadata {

    // Presence
    private final boolean notNull;
    private final boolean notEmpty;
    private final boolean notBlank;

    // Numbers
    private final Long min;
    private final Long max;
    private final boolean positive;
    private final boolean negative;

    // Strings
    private final Integer minLength;
    private final Integer maxLength;
    private final String pattern;
    private final boolean email;
    private final boolean url;
    private final boolean uuid;

    // Time
    private final boolean past;
    private final boolean future;

    public ValidationMetadata(
            boolean notNull,
            boolean notEmpty,
            boolean notBlank,
            Long min,
            Long max,
            boolean positive,
            boolean negative,
            Integer minLength,
            Integer maxLength,
            String pattern,
            boolean email,
            boolean url,
            boolean uuid,
            boolean past,
            boolean future) {

        this.notNull = notNull;
        this.notEmpty = notEmpty;
        this.notBlank = notBlank;

        this.min = min;
        this.max = max;
        this.positive = positive;
        this.negative = negative;

        this.minLength = minLength;
        this.maxLength = maxLength;
        this.pattern = pattern;

        this.email = email;
        this.url = url;
        this.uuid = uuid;

        this.past = past;
        this.future = future;
    }

    /* ================= Presence ================= */

    public boolean isNotNull() {
        return notNull || notEmpty || notBlank;
    }

    public boolean isNotEmpty() {
        return notEmpty || notBlank;
    }

    public boolean isNotBlank() {
        return notBlank;
    }

    /* ================= Numbers ================= */

    public Long getMin() {
        return min;
    }

    public Long getMax() {
        return max;
    }

    public boolean isPositive() {
        return positive;
    }

    public boolean isNegative() {
        return negative;
    }

    /* ================= Strings ================= */

    public Integer getMinLength() {
        return minLength;
    }

    public Integer getMaxLength() {
        return maxLength;
    }

    public String getPattern() {
        return pattern;
    }

    public boolean isEmail() {
        return email;
    }

    public boolean isUrl() {
        return url;
    }

    public boolean isUuid() {
        return uuid;
    }

    /* ================= Time ================= */

    public boolean isPast() {
        return past;
    }

    public boolean isFuture() {
        return future;
    }

    /* ================= Utility ================= */

    public boolean isEmpty() {
        return !notNull
                && !notEmpty
                && !notBlank
                && min == null
                && max == null
                && !positive
                && !negative
                && minLength == null
                && maxLength == null
                && (pattern == null || pattern.isBlank())
                && !email
                && !url
                && !uuid
                && !past
                && !future;
    }

    @Override
    public String toString() {
        return "ValidationMetadata{" + "notNull="
                + notNull + ", notEmpty="
                + notEmpty + ", notBlank="
                + notBlank + ", min="
                + min + ", max="
                + max + ", positive="
                + positive + ", negative="
                + negative + ", minLength="
                + minLength + ", maxLength="
                + maxLength + ", pattern='"
                + pattern + '\'' + ", email="
                + email + ", url="
                + url + ", uuid="
                + uuid + ", past="
                + past + ", future="
                + future + '}';
    }
}
