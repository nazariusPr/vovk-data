package org.nazarius.VovkDataFiles.api;

import java.nio.file.Path;

public class FileDescriptor {

    private final Path path;

    public FileDescriptor(Path path) {
        this.path = path;
    }

    public Path getPath() {
        return path;
    }
}
