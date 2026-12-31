package org.nazarius.VovkDataFiles.api;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.engine.transaction.TransactionScope;

/**
 * Works on a copy of every file that the transaction uses, and replaces the files with their copies on commit. A file
 * is locked from its first use to the end, so other writers in this JVM wait, while readers see the old content.
 */
public final class FileTransaction<D extends FileDescriptor> implements TransactionScope {
    private final BiFunction<D, Path, D> relocate;
    private final Map<Path, WorkingCopy> copies = new LinkedHashMap<>();

    /** @param original the content that the copy started with */
    private record WorkingCopy(Path target, Path path, byte[] original) {}

    /** @param relocate describes a file of the same layout at another path */
    public FileTransaction(BiFunction<D, Path, D> relocate) {
        this.relocate = relocate;
    }

    /** The copy to be used instead of a file */
    public D workingCopy(D descriptor) {
        if (descriptor.isInMemory()) {
            return descriptor;
        }

        Path target = descriptor.getPath().toAbsolutePath().normalize();
        WorkingCopy copy = copies.get(target);
        if (copy == null) {
            copy = copy(target);
            copies.put(target, copy);
        }
        return relocate.apply(descriptor, copy.path());
    }

    private static WorkingCopy copy(Path target) {
        FileLocks.lock(target);
        try {
            byte[] content = Files.readAllBytes(target);
            return new WorkingCopy(target, writeNextTo(target, content), content);
        } catch (IOException e) {
            FileLocks.unlock(target);
            throw new TransactionException("Failed to copy a file for the transaction: " + target, e);
        } catch (RuntimeException | Error e) {
            FileLocks.unlock(target);
            throw e;
        }
    }

    @Override
    public void commit() {
        try {
            List<WorkingCopy> changed = new ArrayList<>();
            for (WorkingCopy copy : copies.values()) {
                if (!hasContent(copy.path(), copy.original())) {
                    changed.add(copy);
                }
            }
            for (WorkingCopy copy : changed) {
                // The lock does not stop other programs, or another manager in the same thread
                if (!Files.exists(copy.target()) || !hasContent(copy.target(), copy.original())) {
                    throw new TransactionException(
                            "The file was changed by someone else during the transaction: " + copy.target());
                }
            }
            replace(changed);
        } catch (IOException e) {
            throw new TransactionException("Failed to commit the changes to files", e);
        } finally {
            release();
        }
    }

    @Override
    public void rollback() {
        release();
    }

    private static void replace(List<WorkingCopy> changed) throws IOException {
        List<WorkingCopy> replaced = new ArrayList<>();
        try {
            for (WorkingCopy copy : changed) {
                move(copy.path(), copy.target());
                replaced.add(copy);
            }
        } catch (IOException e) {
            for (WorkingCopy copy : replaced) {
                try {
                    move(writeNextTo(copy.target(), copy.original()), copy.target());
                } catch (IOException restoreFailure) {
                    e.addSuppressed(restoreFailure);
                }
            }
            throw e;
        }
    }

    private void release() {
        for (WorkingCopy copy : copies.values()) {
            try {
                // Already gone if it has replaced the file
                Files.deleteIfExists(copy.path());
            } catch (IOException ignored) {
                // A leftover copy does no harm, and the outcome is already decided
            } finally {
                FileLocks.forget(copy.path());
                FileLocks.unlock(copy.target());
            }
        }
        copies.clear();
    }

    private static boolean hasContent(Path path, byte[] content) throws IOException {
        return Files.size(path) == content.length && Arrays.equals(Files.readAllBytes(path), content);
    }

    // In the same directory, because a file can only be replaced atomically within one file system
    private static Path writeNextTo(Path target, byte[] content) throws IOException {
        Path file = Files.createTempFile(target.getParent(), "tx-" + target.getFileName() + "-", ".tmp");
        try {
            return Files.write(file, content);
        } catch (IOException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }

    private static void move(Path from, Path to) throws IOException {
        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
