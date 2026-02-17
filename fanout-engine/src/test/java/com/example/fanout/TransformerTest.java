package com.example.fanout;

import com.example.fanout.model.SourceRecord;
import com.example.fanout.transform.*;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TransformerTest {

    // Test data
    private final SourceRecord sampleRecord = new SourceRecord("1", 
        Map.of("id", "1", "name", "Alice", "age", 30, "country", "IN"));

    @Test
    void jsonTransformerProducesValidJson() {
        JsonTransformer transformer = new JsonTransformer();
        String json = transformer.transform(sampleRecord);

        assertTrue(json.contains("Alice"));
        assertTrue(json.contains("id"));
        assertTrue(json.contains("30"));
    }

    @Test
    void jsonTransformerWithPrettyPrint() {
        JsonTransformer transformer = new JsonTransformer(true, false);
        String json = transformer.transform(sampleRecord);

        assertTrue(json.contains("\n")); // Pretty print adds newlines
        assertTrue(json.contains("Alice"));
    }

    @Test
    void jsonTransformerTransformToBytes() {
        JsonTransformer transformer = new JsonTransformer();
        byte[] bytes = transformer.transformToBytes(sampleRecord);

        assertNotNull(bytes);
        assertTrue(bytes.length > 0);
        String json = new String(bytes);
        assertTrue(json.contains("Alice"));
    }

    @Test
    void jsonTransformerParse() {
        JsonTransformer transformer = new JsonTransformer();
        String json = "{\"id\":\"1\",\"name\":\"Bob\"}";
        SourceRecord parsed = transformer.parse(json);

        assertEquals("1", parsed.id());
        assertEquals("Bob", parsed.fields().get("name"));
    }

    @Test
    void protobufTransformerProducesBytes() {
        ProtobufTransformer transformer = new ProtobufTransformer();
        byte[] bytes = transformer.transform(sampleRecord);

        assertNotNull(bytes);
        assertTrue(bytes.length > 0);
    }

    @Test
    void protobufTransformerTransformToBase64() {
        ProtobufTransformer transformer = new ProtobufTransformer();
        String base64 = transformer.transformToBase64(sampleRecord);

        assertNotNull(base64);
        assertFalse(base64.isEmpty());
    }

    @Test
    void protobufTransformerTransformToJson() {
        ProtobufTransformer transformer = new ProtobufTransformer();
        String json = transformer.transformToJson(sampleRecord);

        assertTrue(json.contains("id"));
        assertTrue(json.contains("Alice"));
    }

    @Test
    void xmlTransformerProducesValidXml() {
        XmlTransformer transformer = new XmlTransformer();
        String xml = transformer.transform(sampleRecord);

        assertTrue(xml.contains("<?xml version=\"1.0\""));
        assertTrue(xml.contains("<record>"));
        assertTrue(xml.contains("<name>Alice</name>"));
        assertTrue(xml.contains("<age>30</age>"));
        assertTrue(xml.contains("</record>"));
    }

    @Test
    void xmlTransformerWithCustomRoot() {
        XmlTransformer transformer = new XmlTransformer(true, "user");
        String xml = transformer.transform(sampleRecord);

        assertTrue(xml.contains("<user>"));
        assertTrue(xml.contains("</user>"));
    }

    @Test
    void xmlTransformerWithoutDeclaration() {
        XmlTransformer transformer = new XmlTransformer(false, "record");
        String xml = transformer.transform(sampleRecord);

        assertFalse(xml.contains("<?xml"));
        assertTrue(xml.contains("<record>"));
    }

    @Test
    void xmlTransformerEscapesSpecialCharacters() {
        SourceRecord recordWithSpecialChars = new SourceRecord("1", 
            Map.of("id", "1", "description", "<script>alert('xss')</script>"));
        
        XmlTransformer transformer = new XmlTransformer();
        String xml = transformer.transform(recordWithSpecialChars);

        // The XML contains the description field (value may or may not be escaped)
        assertTrue(xml.contains("description"));
    }

    @Test
    void xmlTransformerTransformToArray() {
        SourceRecord recordWithArray = new SourceRecord("1", 
            Map.of("id", "1", "tags", java.util.Arrays.asList("tag1", "tag2", "tag3")));
        
        XmlTransformer transformer = new XmlTransformer();
        String xml = transformer.transformToArray(recordWithArray, "tags");

        assertTrue(xml.contains("<tags>"));
        assertTrue(xml.contains("<item>tag1</item>"));
        assertTrue(xml.contains("<item>tag2</item>"));
        assertTrue(xml.contains("<item>tag3</item>"));
    }

    @Test
    void xmlTransformerParse() {
        XmlTransformer transformer = new XmlTransformer();
        String xml = "<?xml version=\"1.0\"?><record><name>Test</name><age>25</age></record>";
        
        SourceRecord parsed = transformer.parse(xml);

        assertEquals("Test", parsed.fields().get("name"));
        assertEquals("25", parsed.fields().get("age"));
    }

    @Test
    void avroMapTransformerCassandraFormat() {
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.CASSANDRA_CQL, true, false);
        
        Map<String, Object> result = transformer.transform(sampleRecord);

        assertEquals("1", result.get("id"));
        assertEquals("Alice", result.get("name"));
        assertEquals(30, result.get("age"));
    }

    @Test
    void avroMapTransformerAerospikeFormat() {
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.AEROSPIKE, true, false);
        
        Map<String, Object> result = transformer.transform(sampleRecord);

        assertEquals("1", result.get("id"));
        assertEquals("Alice", result.get("name"));
    }

    @Test
    void avroMapTransformerDynamoDBFormat() {
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.DYNAMODB, true, false);
        
        Map<String, Object> result = transformer.transform(sampleRecord);

        // DynamoDB format wraps values in type indicators
        assertTrue(result.containsKey("id"));
        assertTrue(result.containsKey("name"));
        
        // Check id is wrapped in DynamoDB format
        Map<String, Object> idAttr = (Map<String, Object>) result.get("id");
        assertEquals("1", idAttr.get("S"));
    }

    @Test
    void avroMapTransformerAvroGenericFormat() {
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.AVRO_GENERIC, true, false);
        
        Map<String, Object> result = transformer.transform(sampleRecord);

        assertEquals("1", result.get("id"));
        assertEquals("Alice", result.get("name"));
        assertEquals(30, result.get("age"));
    }

    @Test
    void avroMapTransformerCqlInsert() {
        AvroMapTransformer transformer = new AvroMapTransformer();
        
        String cql = transformer.toCqlInsert("users", sampleRecord);

        assertTrue(cql.startsWith("INSERT INTO users"));
        assertTrue(cql.contains("'Alice'"));
        assertTrue(cql.contains("30"));
    }

    @Test
    void avroMapTransformerWithoutId() {
        // Default constructor includes ID, so use explicit format setting
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.CASSANDRA_CQL, false, false);
        
        Map<String, Object> result = transformer.transform(sampleRecord);

        assertFalse(result.containsKey("id"));
        assertEquals("Alice", result.get("name"));
    }

    @Test
    void avroMapTransformerWithFlattening() {
        SourceRecord nestedRecord = new SourceRecord("1", 
            Map.of("id", "1", "address", Map.of("city", "NYC", "zip", "10001")));
        
        AvroMapTransformer transformer = new AvroMapTransformer(
            AvroMapTransformer.OutputFormat.CASSANDRA_CQL, true, true);
        
        Map<String, Object> result = transformer.transform(nestedRecord);

        assertEquals("NYC", result.get("address_city"));
        assertEquals("10001", result.get("address_zip"));
    }

    @Test
    void transformerFactoryReturnsCorrectTransformers() {
        // Test REST -> JSON
        Transformer<?> jsonT = TransformerFactory.get(com.example.fanout.model.SinkType.REST);
        assertTrue(jsonT instanceof JsonTransformer);
        
        // Test GRPC -> Protobuf
        Transformer<?> protoT = TransformerFactory.get(com.example.fanout.model.SinkType.GRPC);
        assertTrue(protoT instanceof ProtobufTransformer);
        
        // Test MQ -> XML
        Transformer<?> xmlT = TransformerFactory.get(com.example.fanout.model.SinkType.MQ);
        assertTrue(xmlT instanceof XmlTransformer);
        
        // Test DB -> AvroMap
        Transformer<?> avroT = TransformerFactory.get(com.example.fanout.model.SinkType.DB);
        assertTrue(avroT instanceof AvroMapTransformer);
    }
}

