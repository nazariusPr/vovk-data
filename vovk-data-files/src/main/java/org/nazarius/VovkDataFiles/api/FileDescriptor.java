package org.nazarius.VovkDataFiles.api;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class FileDescriptor {

    private final Path path;
    private final byte[] content;

    // Disk-based constructor
    public FileDescriptor(Path path) {
        this.path = Objects.requireNonNull(path);
        this.content = null;
    }

    // In-memory constructor
    public FileDescriptor(byte[] content) {
        this.path = null;
        this.content = Objects.requireNonNull(content);
    }

    public boolean isInMemory() {
        return content != null;
    }

    public Path getPath() {
        return path;
    }

    public InputStream getInputStream() {
        if (isInMemory()) {
            return new ByteArrayInputStream(content);
        } else {
            try {
                return Files.newInputStream(path);
            } catch (Exception e) {
                throw new RuntimeException("Cannot open file input stream", e);
            }
        }
    }

    /**
     * Returns a Reader for the file content using UTF-8 by default.
     * Wraps the InputStream for consistency and efficiency.
     */
    public Reader getReader() {
        return getReader(StandardCharsets.UTF_8);
    }

    /**
     * Returns a Reader for the file content using the specified charset.
     */
    public Reader getReader(Charset charset) {
        Objects.requireNonNull(charset, "Charset must not be null");
        return new InputStreamReader(getInputStream(), charset);
    }

    public long size() {
        if (isInMemory()) {
            return content.length;
        } else {
            try {
                return Files.size(path);
            } catch (Exception e) {
                throw new RuntimeException("Cannot get file size", e);
            }
        }
    }
}
