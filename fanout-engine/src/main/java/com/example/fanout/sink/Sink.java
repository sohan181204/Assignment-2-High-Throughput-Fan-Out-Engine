package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;

public interface Sink<T> {
    SinkType type();
    SinkResult send(T payload) throws Exception;
}

