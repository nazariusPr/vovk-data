package org.nazarius.VovkDataCore.engine.scanner;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.metadata.ValidationMetadata;

public class DefaultEntityScanner implements EntityScanner {

    private static final DefaultEntityScanner INSTANCE = new DefaultEntityScanner();

    private DefaultEntityScanner() {}

    public static DefaultEntityScanner getInstance() {
        return INSTANCE;
    }

    @Override
    public <T> TableMetadata<T> scan(Class<T> clazz) {
        return scanStatic(clazz);
    }

    public static <T> TableMetadata<T> scanStatic(Class<T> clazz) {
        String tableName = getTableName(clazz);
        Map<String, ColumnMetadata> columns = getColumns(clazz);
        return new TableMetadata<>(tableName, columns, clazz);
    }

    private static String getTableName(Class<?> clazz) {
        Entity table = clazz.getAnnotation(Entity.class);

        if (table != null && !table.name().isBlank()) {
            return table.name();
        }

        return clazz.getSimpleName();
    }

    // Inherited fields come first; a subclass field replaces a parent field with the same name
    private static List<Field> getFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();

        // JDK parents are skipped: their internals are not data and are closed to reflection
        for (Class<?> type = clazz; type != null && !type.getName().startsWith("java."); type = type.getSuperclass()) {
            fields.addAll(0, Arrays.asList(type.getDeclaredFields()));
        }

        return fields;
    }

    private static Map<String, ColumnMetadata> getColumns(Class<?> clazz) {
        Map<String, ColumnMetadata> columns = new LinkedHashMap<>();

        for (Field field : getFields(clazz)) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()) {
                continue;
            }

            field.setAccessible(true);
            boolean nullable = true;
            boolean unique = false;
            int length = 255;
            boolean isPrimaryKey = field.isAnnotationPresent(PrimaryKey.class);
            GenerationType generationType = GenerationType.NONE;
            String name = field.getName();

            if (field.isAnnotationPresent(Column.class)) {
                Column col = field.getAnnotation(Column.class);
                if (!col.name().isBlank()) {
                    name = col.name();
                }
                nullable = col.nullable();
                unique = col.unique();
                length = col.length();
            }

            if (isPrimaryKey) {
                PrimaryKey pk = field.getAnnotation(PrimaryKey.class);
                generationType = pk != null ? pk.strategy() : GenerationType.NONE;
            }

            ValidationMetadata validationMetadata = null;
            if (field.isAnnotationPresent(Validate.class)) {
                validationMetadata = getValidationMetadata(field);
            }

            ColumnMetadata columnMetadata = new ColumnMetadata(
                    name, nullable, unique, length, isPrimaryKey, generationType, validationMetadata, field);
            columns.put(field.getName(), columnMetadata);
        }

        return columns;
    }

    private static ValidationMetadata getValidationMetadata(Field field) {
        Validate v = field.getAnnotation(Validate.class);
        if (v == null) {
            return null;
        }

        return new ValidationMetadata(
                v.notNull(),
                v.notEmpty(),
                v.notBlank(),
                v.min() != Long.MIN_VALUE ? v.min() : null,
                v.max() != Long.MAX_VALUE ? v.max() : null,
                v.positive(),
                v.negative(),
                v.minLength() > 0 ? v.minLength() : null,
                v.maxLength() < Integer.MAX_VALUE ? v.maxLength() : null,
                v.pattern().isBlank() ? null : v.pattern(),
                v.email(),
                v.url(),
                v.uuid(),
                v.past(),
                v.future());
    }
}
