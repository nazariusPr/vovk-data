package org.nazarius.VovkDataFiles.json;

import java.nio.file.Path;
import org.nazarius.VovkDataFiles.api.FileDescriptor;

public class JsonFileDescriptor extends FileDescriptor {

    // Optional: name of the property representing the array of rows/entities
    // If null, assumes root is an array
    private final String arrayPropertyName;

    // Disk-based constructors
    public JsonFileDescriptor(Path path) {
        super(path);
        this.arrayPropertyName = null; // default: root is array
    }

    public JsonFileDescriptor(Path path, String arrayPropertyName) {
        super(path);
        this.arrayPropertyName = arrayPropertyName;
    }

    // In-memory constructors
    public JsonFileDescriptor(byte[] inMemoryContent) {
        super(inMemoryContent);
        this.arrayPropertyName = null;
    }

    public JsonFileDescriptor(byte[] inMemoryContent, String arrayPropertyName) {
        super(inMemoryContent);
        this.arrayPropertyName = arrayPropertyName;
    }

    public String getArrayPropertyName() {
        return arrayPropertyName;
    }

    public static JsonFileDescriptor requireJson(FileDescriptor descriptor) {
        if (!(descriptor instanceof JsonFileDescriptor json)) {
            throw new IllegalArgumentException("JSON manager requires JsonFileDescriptor, but got "
                    + (descriptor == null ? "null" : descriptor.getClass().getSimpleName()));
        }
        return json;
    }
}
