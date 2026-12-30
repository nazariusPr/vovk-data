package org.nazarius.VovkDataFiles.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * The file of every entity class: one registered by hand or, if there is a directory, one named after the table of the
 * entity. Depending on the {@link SchemaMode}, missing files are created.
 */
public final class FileRegistry<D extends FileDescriptor> {
    private final String format;
    private final Path directory;
    private final SchemaMode schemaMode;
    private final Function<Path, D> toDescriptor;
    private final FileEntityPersister<D> persister;

    private final Map<Class<?>, D> files = new ConcurrentHashMap<>();
    private final Set<Class<?>> updated = ConcurrentHashMap.newKeySet();

    /**
     * @param format name of the format, which is also the file extension
     * @param directory where files that are not registered are looked for; null if all of them have to be registered
     */
    public FileRegistry(
            String format,
            Path directory,
            SchemaMode schemaMode,
            Function<Path, D> toDescriptor,
            FileEntityPersister<D> persister) {
        this.format = format;
        this.directory = directory == null ? null : directory.toAbsolutePath().normalize();
        this.schemaMode = schemaMode;
        this.toDescriptor = toDescriptor;
        this.persister = persister;
    }

    public void register(D descriptor, Class<?> clazz) {
        if (files.putIfAbsent(clazz, descriptor) != null) {
            throw new IllegalStateException(format + " file already registered for " + clazz.getSimpleName());
        }
    }

    public boolean unregister(Class<?> clazz) {
        updated.remove(clazz);
        return files.remove(clazz) != null;
    }

    /** The file of an entity class, created or updated if necessary */
    public D find(TableMetadata<?> metadata) {
        D descriptor = files.computeIfAbsent(metadata.getClazz(), clazz -> inDirectory(metadata));
        if (schemaMode != SchemaMode.NONE && !descriptor.isInMemory()) {
            prepare(descriptor, metadata);
        }
        return descriptor;
    }

    private D inDirectory(TableMetadata<?> metadata) {
        if (directory == null) {
            throw new IllegalStateException("No " + format + " file registered for "
                    + metadata.getClazz().getSimpleName());
        }

        Path path = directory
                .resolve(metadata.getTableName() + "." + format.toLowerCase(Locale.ROOT))
                .normalize();
        if (!directory.equals(path.getParent())) {
            throw new IllegalStateException("Table name " + metadata.getTableName() + " of "
                    + metadata.getClazz().getSimpleName() + " cannot be used as a file name");
        }
        return toDescriptor.apply(path);
    }

    private void prepare(D descriptor, TableMetadata<?> metadata) {
        if (!Files.exists(descriptor.getPath())) {
            FileLocks.withLock(descriptor.getPath(), () -> {
                // Another thread may have been first
                if (!Files.exists(descriptor.getPath())) {
                    create(descriptor, metadata);
                }
                return null;
            });
        }

        if (schemaMode == SchemaMode.UPDATE && !updated.contains(metadata.getClazz())) {
            persister.addMissingColumns(descriptor, metadata);
            updated.add(metadata.getClazz());
        }
    }

    private void create(D descriptor, TableMetadata<?> metadata) {
        Path parent = descriptor.getPath().toAbsolutePath().getParent();
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create directory: " + parent, e);
        }
        persister.create(descriptor, metadata);
    }
}
