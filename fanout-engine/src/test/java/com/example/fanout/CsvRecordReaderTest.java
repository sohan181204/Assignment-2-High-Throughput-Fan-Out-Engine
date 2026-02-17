package com.example.fanout;

import com.example.fanout.ingestion.CsvRecordReader;
import com.example.fanout.ingestion.RecordReader;
import com.example.fanout.model.SourceRecord;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CsvRecordReaderTest {

    @Test
    void csvReaderStreamsRecordsCorrectly() throws Exception {
        Path tempFile = Files.createTempFile("test", ".csv");
        Files.write(tempFile, List.of(
            "id,name,age",
            "1,Alice,30",
            "2,Bob,25"
        ));

        try (RecordReader reader = new CsvRecordReader(tempFile)) {
            assertTrue(reader.hasNext());

            SourceRecord r1 = reader.next();
            assertEquals("1", r1.id());
            assertEquals("Alice", r1.fields().get("name"));

            SourceRecord r2 = reader.next();
            assertEquals("2", r2.id());
            assertEquals("Bob", r2.fields().get("name"));

            assertFalse(reader.hasNext());
        }
    }
}

