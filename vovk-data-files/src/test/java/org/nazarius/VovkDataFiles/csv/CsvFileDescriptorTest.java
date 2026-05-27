package org.nazarius.VovkDataFiles.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataFiles.api.FileDescriptor;

class CsvFileDescriptorTest {

    @Test
    void inMemoryCsvOptions() {
        CsvFileDescriptor descriptor =
                new CsvFileDescriptor("a,b".getBytes(StandardCharsets.UTF_8), true, ';');

        assertTrue(descriptor.hasHeader());
        assertEquals(';', descriptor.getDelimiter());
        assertTrue(descriptor.isInMemory());
    }

    @Test
    void requireCsvAcceptsCsvDescriptor() {
        CsvFileDescriptor csv = new CsvFileDescriptor(new byte[0], false);
        assertSame(csv, CsvFileDescriptor.requireCsv(csv));
    }

    @Test
    void requireCsvRejectsOtherDescriptors() {
        FileDescriptor generic = new FileDescriptor(new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> CsvFileDescriptor.requireCsv(generic));
        assertThrows(IllegalArgumentException.class, () -> CsvFileDescriptor.requireCsv(null));
    }
}
