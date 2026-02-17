package com.example.fanout.transform;

import com.example.fanout.model.SinkType;

public class TransformerFactory {

    public static Transformer<?> get(SinkType type) {
        return switch (type) {
            case REST -> new JsonTransformer();
            case GRPC -> new ProtobufTransformer();
            case MQ -> new XmlTransformer();
            case DB -> new AvroMapTransformer();
            case ELASTICSEARCH -> new ElasticJsonTransformer();
        };
    }
}

