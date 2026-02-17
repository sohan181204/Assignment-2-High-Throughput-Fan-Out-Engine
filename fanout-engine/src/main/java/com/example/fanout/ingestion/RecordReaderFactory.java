package com.example.fanout.ingestion;

import com.example.fanout.config.AppConfig;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Factory for creating RecordReader instances based on file type.
 * Supports automatic file type detection based on file extension.
 */
public class RecordReaderFactory {

    /**
     * Create a RecordReader based on configuration.
     * Supports explicit type setting or automatic detection via file extension.
     * 
     * @param path Path to the input file
     * @param inputConfig Input configuration containing type and optional parameters
     * @return RecordReader instance
     */
    public static RecordReader create(Path path, AppConfig.InputConfig inputConfig) throws Exception {
        String type = inputConfig.type;
        
        // Auto-detect if type is null, empty, or "AUTO"
        if (type == null || type.trim().isEmpty() || "AUTO".equalsIgnoreCase(type)) {
            type = detectFileType(path);
            System.out.println("Auto-detected file type: " + type + " for file: " + path.getFileName());
        }
        
        return createReader(path, inputConfig, type);
    }

    /**
     * Detect file type based on file extension
     */
    private static String detectFileType(Path path) {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        
        if (fileName.endsWith(".csv")) {
            return "CSV";
        } else if (fileName.endsWith(".jsonl") || fileName.endsWith(".json")) {
            return "JSONL";
        } else if (fileName.endsWith(".fixed") || fileName.endsWith(".fw") || fileName.endsWith(".fwf")) {
            return "FIXED_WIDTH";
        }
        
        // Default to CSV if unknown
        System.out.println("Unknown file extension, defaulting to CSV");
        return "CSV";
    }

    /**
     * Create the appropriate RecordReader based on type
     */
    private static RecordReader createReader(Path path, AppConfig.InputConfig inputConfig, String type) 
            throws Exception {
        
        switch (type.toUpperCase(Locale.ROOT)) {
            case "CSV":
                return new CsvRecordReader(path);
                
            case "JSONL":
                return new JsonlRecordReader(path);
                
            case "FIXED_WIDTH":
                // Fixed-width requires column widths configuration
                if (inputConfig.columnWidths == null || inputConfig.columnWidths.length == 0) {
                    throw new IllegalArgumentException(
                        "Fixed-width format requires columnWidths configuration in application.yaml");
                }
                return new FixedWidthRecordReader(
                    path, 
                    inputConfig.columnWidths, 
                    inputConfig.columnNames
                );
                
            default:
                throw new IllegalArgumentException(
                    "Unsupported input type: " + type + 
                    ". Supported types: CSV, JSONL, FIXED_WIDTH, or AUTO for auto-detection");
        }
    }
}

