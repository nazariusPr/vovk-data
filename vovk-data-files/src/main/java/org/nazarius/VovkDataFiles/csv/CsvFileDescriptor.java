package org.nazarius.VovkDataFiles.csv;

import java.nio.file.Path;
import org.nazarius.VovkDataFiles.api.FileDescriptor;

public class CsvFileDescriptor extends FileDescriptor {

    private final boolean hasHeader;
    private final char delimiter; // optional, default ','

    public CsvFileDescriptor(Path path, boolean hasHeader) {
        this(path, hasHeader, ',');
    }

    public CsvFileDescriptor(Path path, boolean hasHeader, char delimiter) {
        super(path);
        this.hasHeader = hasHeader;
        this.delimiter = delimiter;
    }

    public boolean hasHeader() {
        return hasHeader;
    }

    public char getDelimiter() {
        return delimiter;
    }

    public static CsvFileDescriptor requireCsv(FileDescriptor descriptor) {
        if (!(descriptor instanceof CsvFileDescriptor csv)) {
            throw new IllegalArgumentException("CSV manager requires CsvFileDescriptor, but got "
                    + (descriptor == null ? "null" : descriptor.getClass().getSimpleName()));
        }
        return csv;
    }
}
