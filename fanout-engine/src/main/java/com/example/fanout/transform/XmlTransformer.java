package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;
import java.util.HashMap;
import java.util.Map;

public class XmlTransformer implements Transformer<String> {

    private final boolean includeXmlDeclaration;
    private final String rootElement;

    public XmlTransformer() {
        this(true, "record");
    }

    public XmlTransformer(boolean includeXmlDeclaration, String rootElement) {
        this.includeXmlDeclaration = includeXmlDeclaration;
        this.rootElement = rootElement;
    }

    @Override
    public String transform(SourceRecord record) {
        return generateXml(record);
    }

    private String generateXml(SourceRecord record) {
        StringBuilder xml = new StringBuilder();

        if (includeXmlDeclaration) {
            xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        }

        xml.append("<").append(rootElement).append(">");

        if (record.id() != null) {
            xml.append("<id>").append(escapeElement(record.id())).append("</id>");
        }

        for (var entry : record.fields().entrySet()) {
            String key = entry.getKey();
            if ("id".equals(key)) continue;

            Object value = entry.getValue();
            if (value == null) continue;

            xml.append("<").append(key).append(">");
            xml.append(escapeElement(String.valueOf(value)));
            xml.append("</").append(key).append(">");
        }

        xml.append("</").append(rootElement).append(">");
        return xml.toString();
    }

    private String escapeElement(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }

    private String escapeAttribute(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }

    public String transformToArray(SourceRecord record, String arrayFieldName) {
        Object arrayValue = record.fields().get(arrayFieldName);
        if (arrayValue == null) {
            return "<" + arrayFieldName + "/>";
        }

        StringBuilder xml = new StringBuilder();
        xml.append("<").append(arrayFieldName).append(">");

        if (arrayValue instanceof Iterable) {
            for (Object item : (Iterable<?>) arrayValue) {
                xml.append("<item>").append(escapeElement(String.valueOf(item))).append("</item>");
            }
        } else {
            xml.append("<item>").append(escapeElement(String.valueOf(arrayValue))).append("</item>");
        }

        xml.append("</").append(arrayFieldName).append(">");
        return xml.toString();
    }

    public SourceRecord parse(String xml) {
        try {
            Map<String, Object> fields = new HashMap<>();
            xml = xml.replaceAll("<\\?xml[^>]*\\?>", "");
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("<([^/>]+)>([^<]*)</\\1>");
            java.util.regex.Matcher matcher = pattern.matcher(xml);
            while (matcher.find()) {
                fields.put(matcher.group(1), matcher.group(2));
            }
            String id = (String) fields.get("id");
            return new SourceRecord(id, fields);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse XML: " + e.getMessage(), e);
        }
    }
}
