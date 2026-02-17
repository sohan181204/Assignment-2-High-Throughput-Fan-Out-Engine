package com.example.fanout.ingestion;

import com.example.fanout.model.SourceRecord;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class JsonlRecordReader implements RecordReader {

    private final BufferedReader reader;
    private final ObjectMapper mapper = new ObjectMapper();
    private String nextLine;

    public JsonlRecordReader(Path path) throws IOException {
        reader = Files.newBufferedReader(path);
        advance();
    }

    private void advance() throws IOException {
        nextLine = reader.readLine();
        // Skip empty lines
        while (nextLine != null && nextLine.trim().isEmpty()) {
            nextLine = reader.readLine();
        }
    }

    @Override
    public boolean hasNext() {
        return nextLine != null;
    }

    @Override
    public SourceRecord next() {
        if (nextLine == null) {
            throw new IllegalStateException("No more records");
        }

        try {
            Map<String, Object> map = mapper.readValue(nextLine, Map.class);

            String id = map.get("id").toString();

            advance(); // move to next valid line
            return new SourceRecord(id, map);

        } catch (Exception e) {
            throw new RuntimeException("Invalid JSONL record: " + nextLine, e);
        }
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
