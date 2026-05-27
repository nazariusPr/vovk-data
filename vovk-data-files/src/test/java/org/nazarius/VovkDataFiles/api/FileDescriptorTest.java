package org.nazarius.VovkDataFiles.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FileDescriptorTest {

    @Test
    void inMemoryDescriptor() throws Exception {
        byte[] content = "hello,world".getBytes(StandardCharsets.UTF_8);
        FileDescriptor descriptor = new FileDescriptor(content);

        assertTrue(descriptor.isInMemory());
        assertEquals(content.length, descriptor.size());

        try (BufferedReader reader = new BufferedReader(descriptor.getReader())) {
            assertEquals("hello,world", reader.readLine());
        }
    }

    @Test
    void inMemoryInputStream() throws Exception {
        byte[] content = "data".getBytes(StandardCharsets.UTF_8);
        FileDescriptor descriptor = new FileDescriptor(content);

        assertEquals("data", new String(descriptor.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        assertFalse(descriptor.getPath() != null);
    }
}
