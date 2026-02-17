package com.example.fanout.ingestion;

import com.example.fanout.model.SourceRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Fixed-width file record reader.
 * Reads records from fixed-width format files where each field has a predefined width.
 * Does not load entire file into memory - streams line by line.
 */
public class FixedWidthRecordReader implements RecordReader {

    private final BufferedReader reader;
    private final int[] columnWidths;
    private final String[] columnNames;
    private String nextLine;
    private long recordIndex = 0;

    /**
     * @param path File path
     * @param columnWidths Array of column widths
     * @param columnNames Optional column names (can be null)
     */
    public FixedWidthRecordReader(Path path, int[] columnWidths, String[] columnNames) throws IOException {
        this.reader = Files.newBufferedReader(path);
        this.columnWidths = columnWidths;
        this.columnNames = columnNames;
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

        String line = nextLine;
        List<String> values = new ArrayList<>();
        
        int position = 0;
        for (int i = 0; i < columnWidths.length; i++) {
            int width = columnWidths[i];
            int endPos = Math.min(position + width, line.length());
            
            String value;
            if (position >= line.length()) {
                value = "";
            } else {
                value = line.substring(position, endPos).trim();
            }
            values.add(value);
            position += width;
        }

        // Build field map
        java.util.Map<String, Object> fieldMap = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.size(); i++) {
            String key;
            if (columnNames != null && i < columnNames.length && columnNames[i] != null) {
                key = columnNames[i];
            } else {
                key = "field_" + i;
            }
            fieldMap.put(key, values.get(i));
        }

        recordIndex++;
        
        try {
            advance(); // move to next valid line
        } catch (IOException e) {
            throw new RuntimeException("Error reading next line", e);
        }
        
        return new SourceRecord(String.valueOf(recordIndex), fieldMap);
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}

