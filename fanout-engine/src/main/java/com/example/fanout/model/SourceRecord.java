package com.example.fanout.model;

import java.util.Map;

public record SourceRecord(
    String id,
    Map<String, Object> fields
) {}

