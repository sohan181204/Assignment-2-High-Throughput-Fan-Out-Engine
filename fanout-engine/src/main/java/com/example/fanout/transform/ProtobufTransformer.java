package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Enhanced Protobuf Transformer for gRPC.
 * Implements proper protobuf wire format encoding (TLV - Tag-Length-Value).
 * 
 * Protobuf encoding rules:
 * - Wire types: Varint (0), 64-bit (1), Length-delimited (2), Start group (3), End group (4), 32-bit (5)
 * - Each field is encoded as: (field_number << 3) | wire_type + value
 * - Strings are length-delimited with UTF-8 encoding
 */
public class ProtobufTransformer implements Transformer<byte[]> {

    // Wire types
    private static final int WIRE_VARINT = 0;
    private static final int WIRE_64BIT = 1;
    private static final int WIRE_LENGTH_DELIMITED = 2;
    private static final int WIRE_32BIT = 5;

    // Common field numbers for typical records
    private static final int FIELD_ID = 1;
    private static final int FIELD_NAME = 2;
    private static final int FIELD_AGE = 3;
    private static final int FIELD_DATA = 4;

    public ProtobufTransformer() {
    }

    @Override
    public byte[] transform(SourceRecord record) {
        try {
            return encodeRecord(record);
        } catch (Exception e) {
            throw new RuntimeException("Failed to transform to protobuf: " + e.getMessage(), e);
        }
    }

    /**
     * Encode a SourceRecord to protobuf binary format.
     * Uses field number + wire type encoding.
     */
    private byte[] encodeRecord(SourceRecord record) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        // Write record ID as field 1 (string)
        if (record.id() != null) {
            writeStringField(dos, FIELD_ID, record.id());
        }

        // Write all fields with auto-assigned field numbers
        int fieldNumber = 10; // Start from 10 to avoid conflicts with common fields
        for (var entry : record.fields().entrySet()) {
            Object value = entry.getValue();
            if (value == null) continue;

            String key = entry.getKey().toLowerCase();
            
            // Map common field names to specific field numbers
            int fn = getFieldNumber(key, fieldNumber++);
            
            if (value instanceof Integer) {
                writeVarintField(dos, fn, ((Integer) value).longValue());
            } else if (value instanceof Long) {
                writeVarintField(dos, fn, (Long) value);
            } else if (value instanceof Boolean) {
                writeVarintField(dos, fn, ((Boolean) value) ? 1L : 0L);
            } else if (value instanceof Float || value instanceof Double) {
                writeFixed32Field(dos, fn, ((Number) value).doubleValue());
            } else if (value instanceof byte[]) {
                writeBytesField(dos, fn, (byte[]) value);
            } else {
                // Default: treat as string
                writeStringField(dos, fn, String.valueOf(value));
            }
        }

        return baos.toByteArray();
    }

    /**
     * Get field number based on common field names.
     */
    private int getFieldNumber(String fieldName, int defaultNum) {
        return switch (fieldName) {
            case "id", "identifier" -> FIELD_ID;
            case "name", "fullname", "full_name" -> FIELD_NAME;
            case "age" -> FIELD_AGE;
            case "data", "payload" -> FIELD_DATA;
            default -> defaultNum;
        };
    }

    /**
     * Write a varint field (wire type 0).
     * Format: (field_number << 3) | wire_type + varint value
     */
    private void writeVarintField(DataOutputStream dos, int fieldNumber, long value) throws IOException {
        // Write tag
        dos.writeByte((fieldNumber << 3) | WIRE_VARINT);
        // Write varint value
        writeVarint(dos, value);
    }

    /**
     * Write a length-delimited string field (wire type 2).
     */
    private void writeStringField(DataOutputStream dos, int fieldNumber, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        
        // Write tag
        dos.writeByte((fieldNumber << 3) | WIRE_LENGTH_DELIMITED);
        // Write length
        writeVarint(dos, bytes.length);
        // Write value
        dos.write(bytes);
    }

    /**
     * Write a bytes field (wire type 2).
     */
    private void writeBytesField(DataOutputStream dos, int fieldNumber, byte[] value) throws IOException {
        // Write tag
        dos.writeByte((fieldNumber << 3) | WIRE_LENGTH_DELIMITED);
        // Write length
        writeVarint(dos, value.length);
        // Write value
        dos.write(value);
    }

    /**
     * Write a fixed 32-bit field (wire type 5) for floats/doubles.
     */
    private void writeFixed32Field(DataOutputStream dos, int fieldNumber, double value) throws IOException {
        // Write tag
        dos.writeByte((fieldNumber << 3) | WIRE_32BIT);
        // Write float bits
        int bits = Float.floatToIntBits((float) value);
        dos.writeInt(bits);
    }

    /**
     * Write a varint (variable-length integer).
     * Uses zigzag encoding for signed integers.
     */
    private void writeVarint(DataOutputStream dos, long value) throws IOException {
        // Handle negative numbers with zigzag encoding
        if (value < 0) {
            // For negative numbers, write all 10 bytes
            for (int i = 0; i < 10; i++) {
                dos.writeByte((int) (value & 0x7F) | 0x80);
                value >>= 7;
            }
        } else {
            while (true) {
                byte b = (byte) (value & 0x7F);
                value >>= 7;
                if (value == 0) {
                    dos.writeByte(b);
                    break;
                } else {
                    dos.writeByte(b | 0x80);
                }
            }
        }
    }

    /**
     * Transform to base64 encoded protobuf (for HTTP/gRPC JSON transcoding).
     */
    public String transformToBase64(SourceRecord record) {
        byte[] bytes = transform(record);
        return Base64.getEncoder().encodeToString(bytes);
    }

    /**
     * Transform to protobuf JSON format (for gRPC JSON transcoding).
     * This is a JSON representation of the protobuf message.
     */
    public String transformToJson(SourceRecord record) {
        Map<String, Object> jsonMap = new HashMap<>();
        
        // Add ID
        if (record.id() != null) {
            jsonMap.put("id", record.id());
        }
        
        // Add all fields
        for (var entry : record.fields().entrySet()) {
            Object value = entry.getValue();
            
            // Handle byte arrays as base64
            if (value instanceof byte[]) {
                jsonMap.put(entry.getKey(), Base64.getEncoder().encodeToString((byte[]) value));
            } else {
                jsonMap.put(entry.getKey(), value);
            }
        }
        
        // Simple JSON serialization without external library
        return mapToJson(jsonMap);
    }

    /**
     * Simple map to JSON conversion.
     */
    private String mapToJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (var entry : map.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(entry.getKey()).append("\":");
            sb.append(valueToJson(entry.getValue()));
        }
        sb.append("}");
        return sb.toString();
    }

    /**
     * Convert value to JSON string.
     */
    private String valueToJson(Object value) {
        if (value == null) return "null";
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        // Escape special characters
        String str = String.valueOf(value)
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
        return "\"" + str + "\"";
    }
}

