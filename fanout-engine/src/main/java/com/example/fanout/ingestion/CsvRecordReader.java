package com.example.fanout.ingestion;

import com.example.fanout.model.SourceRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CSV record reader with RFC 4180 compliance.
 * Handles quoted fields, embedded commas, and escaped quotes.
 * Does not load entire file into memory - streams line by line.
 */
public class CsvRecordReader implements RecordReader {

    private final BufferedReader reader;
    private final String[] headers;
    private String nextLine;
    private long lineNumber = 0;

    public CsvRecordReader(Path path) throws IOException {
        this(path, true); // default: has header
    }

    public CsvRecordReader(Path path, boolean hasHeader) throws IOException {
        reader = Files.newBufferedReader(path);

        // Read header
        String headerLine = reader.readLine();
        lineNumber++;

        if (headerLine == null) {
            throw new IllegalArgumentException("CSV file is empty");
        }

        if (hasHeader) {
            headers = parseCsvLine(headerLine);
            // Read first data line
            nextLine = reader.readLine();
            lineNumber++;
        } else {
            // Generate column names for files without header
            String[] firstLine = parseCsvLine(headerLine);
            headers = new String[firstLine.length];
            for (int i = 0; i < headers.length; i++) {
                headers[i] = "column_" + i;
            }
            nextLine = headerLine;
        }

        // Skip empty lines at the start
        while (nextLine != null && nextLine.trim().isEmpty()) {
            nextLine = reader.readLine();
            lineNumber++;
        }
    }

    /**
     * Parse a CSV line handling:
     * - Quoted fields: "field with, comma"
     * - Escaped quotes: "He said ""hello"""
     * - Regular fields: field without quotes
     */
    private String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder currentField = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (inQuotes) {
                if (c == '"') {
                    // Check for escaped quote
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        currentField.append('"');
                        i++; // Skip the next quote
                    } else {
                        // End of quoted field
                        inQuotes = false;
                    }
                } else {
                    currentField.append(c);
                }
            } else {
                if (c == '"') {
                    // Start of quoted field
                    inQuotes = true;
                } else if (c == ',') {
                    // Field separator
                    fields.add(currentField.toString().trim());
                    currentField = new StringBuilder();
                } else {
                    currentField.append(c);
                }
            }
        }

        // Add the last field
        fields.add(currentField.toString().trim());

        return fields.toArray(new String[0]);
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
        String[] values = parseCsvLine(line);

        Map<String, Object> fields = new HashMap<>();

        for (int i = 0; i < headers.length; i++) {
            String value = (i < values.length) ? values[i].trim() : "";
            fields.put(headers[i], value);
        }

        // Generate ID from first column or use UUID
        String id = fields.containsKey("id") ? fields.get("id").toString() 
                : (fields.containsKey("user_id") ? fields.get("user_id").toString() 
                : UUID.randomUUID().toString());

        try {
            nextLine = reader.readLine();
            lineNumber++;

            // Skip empty lines
            while (nextLine != null && nextLine.trim().isEmpty()) {
                nextLine = reader.readLine();
                lineNumber++;
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read CSV line", e);
        }

        return new SourceRecord(id, fields);
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }

    /**
     * Get the current line number for debugging/error reporting
     */
    public long getLineNumber() {
        return lineNumber;
    }
}

