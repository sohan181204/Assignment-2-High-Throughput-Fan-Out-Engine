package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;

import java.util.HashMap;
import java.util.Map;

/**
 * Enhanced Avro/CQL Map Transformer for Wide-column Databases.
 * Supports:
 * - Cassandra CQL map format
 * - Aerospike map bins
 * - DynamoDB attribute map format
 * - ScyllaDB CQL format
 * - Avro GenericRecord compatible maps
 */
public class AvroMapTransformer implements Transformer<Map<String, Object>> {

    public enum OutputFormat {
        CASSANDRA_CQL,   // Cassandra CQL format: {key: value}
        AEROSPIKE,       // Aerospike bins format
        DYNAMODB,        // DynamoDB attribute format
        SCYLLADB,        // ScyllaDB CQL format (same as Cassandra)
        AVRO_GENERIC     // Avro GenericRecord compatible
    }

    private final OutputFormat format;
    private final boolean includeId;
    private final boolean flattenNested;

    public AvroMapTransformer() {
        this(OutputFormat.CASSANDRA_CQL, true, false);
    }

    /**
     * Create transformer with custom settings.
     *
     * @param format        Output format for the target database
     * @param includeId    Include the record ID in the output
     * @param flattenNested Flatten nested maps with underscore prefix
     */
    public AvroMapTransformer(OutputFormat format, boolean includeId, boolean flattenNested) {
        this.format = format;
        this.includeId = includeId;
        this.flattenNested = flattenNested;
    }

    @Override
    public Map<String, Object> transform(SourceRecord record) {
        return switch (format) {
            case CASSANDRA_CQL, SCYLLADB -> toCassandraFormat(record);
            case AEROSPIKE -> toAerospikeFormat(record);
            case DYNAMODB -> toDynamoDBFormat(record);
            case AVRO_GENERIC -> toAvroGenericFormat(record);
        };
    }

    /**
     * Cassandra CQL format: simple key-value map
     * Example: {id: "1", name: "Alice", age: 30}
     */
    private Map<String, Object> toCassandraFormat(SourceRecord record) {
        Map<String, Object> result = new HashMap<>();

        if (includeId && record.id() != null) {
            result.put("id", record.id());
        }

        for (var entry : record.fields().entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            // Skip "id" in fields if includeId is false, or if includeId is true and we already added it from record.id()
            if ("id".equals(key)) {
                if (!includeId) continue;
                // If includeId is true, the id from record.id() takes precedence, skip the one in fields
                if (record.id() != null) continue;
            }

            if (value == null) continue;

            // Handle nested maps with flattening
            if (flattenNested && value instanceof Map) {
                flattenMap(result, key, (Map<String, Object>) value);
            } else {
                result.put(key, convertToCassandraType(value));
            }
        }

        return result;
    }

    /**
     * Aerospike bins format: values are converted to Aerospike-supported types
     * Note: Aerospike supports Integer, Long, Double, String, Bytes, List, Map
     */
    private Map<String, Object> toAerospikeFormat(SourceRecord record) {
        Map<String, Object> result = new HashMap<>();

        if (includeId && record.id() != null) {
            result.put("id", record.id());
        }

        for (var entry : record.fields().entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) continue;

            // Aerospike bin names must be alphanumeric + underscore
            String binName = key.replaceAll("[^a-zA-Z0-9_]", "_");
            result.put(binName, convertToAerospikeType(value));
        }

        return result;
    }

    /**
     * DynamoDB attribute format:
     * {S: "string", N: "30", BOOL: true, L: [...], M: {...}}
     */
    private Map<String, Object> toDynamoDBFormat(SourceRecord record) {
        Map<String, Object> result = new HashMap<>();

        if (includeId && record.id() != null) {
            result.put("id", createDynamoDBAttribute(record.id()));
        }

        for (var entry : record.fields().entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) continue;

            result.put(key, createDynamoDBAttribute(value));
        }

        return result;
    }

    /**
     * Create a DynamoDB attribute wrapper.
     */
    private Map<String, Object> createDynamoDBAttribute(Object value) {
        Map<String, Object> attr = new HashMap<>();

        if (value instanceof String) {
            attr.put("S", value);
        } else if (value instanceof Integer || value instanceof Long) {
            attr.put("N", String.valueOf(value));
        } else if (value instanceof Double || value instanceof Float) {
            attr.put("N", String.valueOf(value));
        } else if (value instanceof Boolean) {
            attr.put("BOOL", value);
        } else if (value instanceof byte[]) {
            attr.put("B", java.util.Base64.getEncoder().encodeToString((byte[]) value));
        } else if (value instanceof Map) {
            Map<String, Object> nested = new HashMap<>();
            for (var entry : ((Map<?, ?>) value).entrySet()) {
                nested.put(String.valueOf(entry.getKey()), createDynamoDBAttribute(entry.getValue()));
            }
            attr.put("M", nested);
        } else if (value instanceof Iterable) {
            // List
            java.util.List<Object> list = new java.util.ArrayList<>();
            for (Object item : (Iterable<?>) value) {
                list.add(createDynamoDBAttribute(item));
            }
            attr.put("L", list);
        } else {
            // Default to string
            attr.put("S", String.valueOf(value));
        }

        return attr;
    }

    /**
     * Avro GenericRecord compatible format: Map<String, Object>
     * Values are kept as their native types where possible
     */
    private Map<String, Object> toAvroGenericFormat(SourceRecord record) {
        Map<String, Object> result = new HashMap<>();

        if (includeId && record.id() != null) {
            result.put("id", record.id());
        }

        for (var entry : record.fields().entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) continue;

            // Avro type conversion
            result.put(key, convertToAvroType(value));
        }

        return result;
    }

    /**
     * Convert value to Cassandra-compatible type.
     */
    private Object convertToCassandraType(Object value) {
        if (value instanceof Number) {
            // Keep numbers as-is for Cassandra
            return value;
        } else if (value instanceof Boolean) {
            return value;
        } else if (value instanceof byte[]) {
            // Cassandra blob type - keep as byte[]
            return value;
        } else if (value instanceof java.util.List) {
            // Cassandra list type
            return value;
        } else if (value instanceof java.util.Set) {
            // Cassandra set type
            return value;
        } else if (value instanceof java.util.Map) {
            // Cassandra map type
            return value;
        }
        // Default: convert to string
        return String.valueOf(value);
    }

    /**
     * Convert value to Aerospike-compatible type.
     */
    private Object convertToAerospikeType(Object value) {
        if (value instanceof Integer) {
            return value;
        } else if (value instanceof Long) {
            return value;
        } else if (value instanceof Double) {
            return value;
        } else if (value instanceof Float) {
            return ((Float) value).doubleValue();
        } else if (value instanceof Boolean) {
            return value;
        } else if (value instanceof String) {
            return value;
        } else if (value instanceof byte[]) {
            return value;
        } else if (value instanceof java.util.List) {
            return value;
        } else if (value instanceof java.util.Map) {
            return value;
        }
        return String.valueOf(value);
    }

    /**
     * Convert value to Avro-compatible type.
     */
    private Object convertToAvroType(Object value) {
        if (value instanceof Number || value instanceof Boolean || value instanceof String) {
            return value;
        } else if (value instanceof byte[]) {
            return value;
        } else if (value instanceof java.util.List) {
            return value;
        } else if (value instanceof java.util.Map) {
            return value;
        }
        return String.valueOf(value);
    }

    /**
     * Flatten nested maps.
     */
    private void flattenMap(Map<String, Object> result, String prefix, Map<String, Object> nested) {
        for (var entry : nested.entrySet()) {
            String key = prefix + "_" + entry.getKey();
            Object value = entry.getValue();

            if (value instanceof Map) {
                flattenMap(result, key, (Map<String, Object>) value);
            } else {
                result.put(key, value);
            }
        }
    }

    /**
     * Generate CQL INSERT statement for Cassandra.
     */
    public String toCqlInsert(String tableName, SourceRecord record) {
        Map<String, Object> data = transform(record);
        
        StringBuilder columns = new StringBuilder("(");
        StringBuilder values = new StringBuilder("VALUES (");
        boolean first = true;
        
        for (var entry : data.entrySet()) {
            if (!first) {
                columns.append(", ");
                values.append(", ");
            }
            first = false;
            columns.append(entry.getKey());
            values.append(formatValue(entry.getValue()));
        }
        
        columns.append(")");
        values.append(")");
        
        return "INSERT INTO " + tableName + " " + columns + " " + values + ";";
    }

    /**
     * Format value for CQL.
     */
    private String formatValue(Object value) {
        if (value == null) return "null";
        if (value instanceof String) {
            return "'" + ((String) value).replace("'", "''") + "'";
        }
        if (value instanceof byte[]) {
            byte[] bytes = (byte[]) value;
            StringBuilder sb = new StringBuilder("0x");
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        }
        return String.valueOf(value);
    }
}

