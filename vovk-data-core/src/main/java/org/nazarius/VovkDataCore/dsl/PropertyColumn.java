package org.nazarius.VovkDataCore.dsl;

import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.GeneralUtils;

/** The column behind a {@link Property} */
record PropertyColumn(Class<?> entity, ColumnMetadata column) {

    static PropertyColumn of(Property<?, ?> property) {
        SerializedLambda reference = describe(property);
        String getter = reference.getImplMethodName();
        if (getter.startsWith("lambda$")) {
            throw notAReference(null);
        }

        // The type it is used with, which can be a subclass of the one that declares the getter
        Class<?> entity = MethodType.fromMethodDescriptorString(
                        reference.getInstantiatedMethodType(),
                        property.getClass().getClassLoader())
                .parameterType(0);
        TableMetadata<?> metadata = DefaultEntityScanner.scanStatic(entity);
        Map<String, ColumnMetadata> columns = metadata.getColumns();
        Set<String> names = fieldNames(getter);

        return names.stream()
                .filter(columns::containsKey)
                .findFirst()
                .map(name -> new PropertyColumn(entity, columns.get(name)))
                .orElseThrow(() -> noColumn(entity.getSimpleName() + "::" + getter, names, metadata));
    }

    String getName() {
        return column.getColumnName();
    }

    /** The value to compare the column with: for a relationship the key of the related entity */
    Object toColumnValue(Object value) {
        if (value == null) {
            return null;
        }
        if (column instanceof JoinColumnMetadata join
                && column.getField().getType().isInstance(value)) {
            return join.keyOf(value);
        }

        Class<?> type = GeneralUtils.boxed(column.getType());
        boolean numbers = value instanceof Number && Number.class.isAssignableFrom(type);
        if (!numbers && !type.isInstance(value)) {
            throw new IllegalArgumentException(entity.getSimpleName() + "."
                    + column.getField().getName() + " is a " + type.getSimpleName() + " and cannot be compared with a "
                    + value.getClass().getSimpleName() + ": " + value);
        }
        return value;
    }

    // Java keeps the name of the method only in references that are serializable
    private static SerializedLambda describe(Property<?, ?> property) {
        try {
            Method writeReplace = property.getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            if (writeReplace.invoke(property) instanceof SerializedLambda lambda) {
                return lambda;
            }
        } catch (ReflectiveOperationException e) {
            throw notAReference(e);
        }
        throw notAReference(null);
    }

    private static Set<String> fieldNames(String getter) {
        Set<String> names = new LinkedHashSet<>();
        for (String prefix : new String[] {"get", "is"}) {
            if (getter.startsWith(prefix) && getter.length() > prefix.length()) {
                String rest = getter.substring(prefix.length());
                names.add(Character.toLowerCase(rest.charAt(0)) + rest.substring(1));
                names.add(rest); // getURL can belong to a field URL
            }
        }
        names.add(getter);
        return names;
    }

    private static IllegalArgumentException noColumn(String getter, Set<String> names, TableMetadata<?> metadata) {
        if (metadata.getPrimaryKey() instanceof CompositeKeyMetadata key
                && names.contains(key.getField().getName())) {
            return new IllegalArgumentException(
                    getter + " is a key of several columns. Use their names: " + key.getColumnNames());
        }
        return new IllegalArgumentException(getter + " does not belong to a column. Expected a field named "
                + names.iterator().next() + " that is stored in the table " + metadata.getTableName());
    }

    private static IllegalArgumentException notAReference(Exception cause) {
        return new IllegalArgumentException("Expected a reference to a getter, such as User::getAge", cause);
    }
}
