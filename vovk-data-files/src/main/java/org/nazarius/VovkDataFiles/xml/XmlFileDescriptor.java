package org.nazarius.VovkDataFiles.xml;

import java.nio.file.Path;
import org.nazarius.VovkDataFiles.api.FileDescriptor;

public class XmlFileDescriptor extends FileDescriptor {

    // Optional: name of the element representing a single row/entity
    private final String rowElementName;

    // Disk-based constructors
    public XmlFileDescriptor(Path path) {
        super(path);
        this.rowElementName = "row"; // default
    }

    public XmlFileDescriptor(Path path, String rowElementName) {
        super(path);
        this.rowElementName = rowElementName;
    }

    // In-memory constructors
    public XmlFileDescriptor(byte[] inMemoryContent) {
        super(inMemoryContent);
        this.rowElementName = "row";
    }

    public XmlFileDescriptor(byte[] inMemoryContent, String rowElementName) {
        super(inMemoryContent);
        this.rowElementName = rowElementName;
    }

    public String getRowElementName() {
        return rowElementName;
    }

    public static XmlFileDescriptor requireXml(FileDescriptor descriptor) {
        if (!(descriptor instanceof XmlFileDescriptor xml)) {
            throw new IllegalArgumentException("XML manager requires XmlFileDescriptor, but got "
                    + (descriptor == null ? "null" : descriptor.getClass().getSimpleName()));
        }
        return xml;
    }
}
