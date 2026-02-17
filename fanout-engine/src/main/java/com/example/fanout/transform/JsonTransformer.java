package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Enhanced JSON Transformer for REST APIs.
 * Supports both standard JSON and protobuf-encoded JSON (for gRPC JSON transcoding).
 */
public class JsonTransformer implements Transformer<String> {

    private final ObjectMapper mapper;
    private final boolean prettyPrint;
    private final boolean protobufStyle;

    /**
     * Create transformer with default settings (compact, standard JSON).
     */
    public JsonTransformer() {
        this(false, false);
    }

    /**
     * Create transformer with custom settings.
     *
     * @param prettyPrint    Enable pretty-printing
     * @param protobufStyle  Use protobuf-style encoding (base64 for binary, wire format)
     */
    public JsonTransformer(boolean prettyPrint, boolean protobufStyle) {
        this.mapper = new ObjectMapper();
        if (prettyPrint) {
            this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        }
        this.mapper.configure(JsonGenerator.Feature.ESCAPE_NON_ASCII, true);
        this.prettyPrint = prettyPrint;
        this.protobufStyle = protobufStyle;
    }

    @Override
    public String transform(SourceRecord record) {
        try {
            if (protobufStyle) {
                return transformToProtobufStyle(record);
            }
            return mapper.writeValueAsString(record.fields());
        } catch (Exception e) {
            throw new RuntimeException("Failed to transform to JSON: " + e.getMessage(), e);
        }
    }

    /**
     * Transform to protobuf-style JSON (compatible with gRPC JSON transcoding).
     * Uses proper protobuf types: 
     * - bytes are base64 encoded
     * - integers are preserved
     * - field names match protobuf conventions
     */
    private String transformToProtobufStyle(SourceRecord record) throws Exception {
        Map<String, Object> protoFields = new HashMap<>();
        
        for (var entry : record.fields().entrySet()) {
            Object value = entry.getValue();
            
            // Convert byte arrays to base64
            if (value instanceof byte[]) {
                String base64 = Base64.getEncoder().encodeToString((byte[]) value);
                protoFields.put(entry.getKey(), base64);
            } 
            // Wrap strings that look like numbers
            else if (value instanceof String) {
                String str = (String) value;
                // Keep as string for protobuf string type
                protoFields.put(entry.getKey(), str);
            }
            // All other types pass through
            else {
                protoFields.put(entry.getKey(), value);
            }
        }
        
        // Add the ID as a field if not present
        if (!protoFields.containsKey("id") && record.id() != null) {
            protoFields.put("id", record.id());
        }
        
        return mapper.writeValueAsString(protoFields);
    }

    /**
     * Transform to compact JSON bytes (for efficient transmission).
     */
    public byte[] transformToBytes(SourceRecord record) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            mapper.writeValue(baos, record.fields());
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to transform to JSON bytes: " + e.getMessage(), e);
        }
    }

    /**
     * Transform to a specific JSON field value.
     */
    public String transformField(SourceRecord record, String fieldName) {
        Object value = record.fields().get(fieldName);
        if (value == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to transform field: " + e.getMessage(), e);
        }
    }

    /**
     * Parse JSON string back to SourceRecord.
     */
    public SourceRecord parse(String json) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> fields = mapper.readValue(json, Map.class);
            String id = (String) fields.get("id");
            return new SourceRecord(id, fields);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse JSON: " + e.getMessage(), e);
        }
    }
}

