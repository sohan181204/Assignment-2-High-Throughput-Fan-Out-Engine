package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;
import com.fasterxml.jackson.databind.ObjectMapper;

public class ElasticJsonTransformer implements Transformer<String> {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String transform(SourceRecord record) {
        try {
            return mapper.writeValueAsString(record.fields());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

