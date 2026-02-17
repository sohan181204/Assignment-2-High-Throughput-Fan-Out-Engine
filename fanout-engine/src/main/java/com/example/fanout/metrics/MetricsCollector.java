package com.example.fanout.metrics;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class MetricsCollector {

    private final AtomicLong processed = new AtomicLong();
    private final Map<SinkType, AtomicLong> success = new ConcurrentHashMap<>();
    private final Map<SinkType, AtomicLong> failure = new ConcurrentHashMap<>();

    public void record(SinkType type, SinkResult result) {
        processed.incrementAndGet();
        (result == SinkResult.SUCCESS ? success : failure)
            .computeIfAbsent(type, k -> new AtomicLong())
            .incrementAndGet();
    }

    public void print() {
        System.out.println("Processed: " + processed.get());
        success.forEach((k,v) ->
            System.out.println(k + " SUCCESS: " + v.get())
        );
        failure.forEach((k,v) ->
            System.out.println(k + " FAILURE: " + v.get())
        );
        System.out.println("---------------------------");
    }
}

