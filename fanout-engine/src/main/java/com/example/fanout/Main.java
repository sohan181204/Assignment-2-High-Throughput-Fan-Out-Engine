package com.example.fanout;

import com.example.fanout.config.AppConfig;
import com.example.fanout.config.ConfigLoader;
import com.example.fanout.ingestion.RecordReader;
import com.example.fanout.ingestion.RecordReaderFactory;
import com.example.fanout.metrics.MetricsCollector;
import com.example.fanout.orchestrator.FanOutOrchestrator;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.sink.*;
import com.example.fanout.throttle.RateLimiter;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Main entry point for the fan-out engine.
 * Supports configurable rate limits and retry settings per sink.
 */
public class Main {

    public static void main(String[] args) throws Exception {

        AppConfig config = ConfigLoader.load();
        MetricsCollector metrics = new MetricsCollector();

        List<Sink<?>> sinks = new ArrayList<>();

        // Create sinks with configurable rate limiting and retry settings
        if (config.sinks.get("rest").enabled) {
            RateLimiter rateLimiter = new RateLimiter(config.sinks.get("rest").rateLimit);
            RetryExecutor retryExecutor = createRetryExecutor(config.sinks.get("rest"));
            sinks.add(new RestSink(rateLimiter, retryExecutor));
        }

        if (config.sinks.get("grpc").enabled) {
            RateLimiter rateLimiter = new RateLimiter(config.sinks.get("grpc").rateLimit);
            RetryExecutor retryExecutor = createRetryExecutor(config.sinks.get("grpc"));
            sinks.add(new GrpcSink(rateLimiter, retryExecutor));
        }

        if (config.sinks.get("mq").enabled) {
            RateLimiter rateLimiter = new RateLimiter(config.sinks.get("mq").rateLimit);
            RetryExecutor retryExecutor = createRetryExecutor(config.sinks.get("mq"));
            sinks.add(new MessageQueueSink(rateLimiter, retryExecutor));
        }

        if (config.sinks.get("db").enabled) {
            RateLimiter rateLimiter = new RateLimiter(config.sinks.get("db").rateLimit);
            RetryExecutor retryExecutor = createRetryExecutor(config.sinks.get("db"));
            sinks.add(new WideColumnDbSink(rateLimiter, retryExecutor));
        }

        if (config.sinks.get("elasticsearch").enabled) {
            RateLimiter rateLimiter = new RateLimiter(config.sinks.get("elasticsearch").rateLimit);
            RetryExecutor retryExecutor = createRetryExecutor(config.sinks.get("elasticsearch"));
            sinks.add(new ElasticsearchSink(rateLimiter, retryExecutor));
        }

        // Get queue size from config (default 1000 if not set)
        int queueSize = (config.queue != null && config.queue.size > 0) 
            ? config.queue.size : 1000;
        
        FanOutOrchestrator orchestrator =
            new FanOutOrchestrator(metrics, queueSize);

        // Use factory for auto-detection support
        RecordReader reader = RecordReaderFactory.create(
            Path.of(config.input.path), 
            config.input
        );

        ScheduledExecutorService reporter =
            Executors.newSingleThreadScheduledExecutor();

        reporter.scheduleAtFixedRate(
            metrics::print, 5, 5, TimeUnit.SECONDS
        );

        // Graceful shutdown hook
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutdown signal received. Draining in-flight tasks...");
            orchestrator.shutdown();
            reporter.shutdown();
            System.out.println("Shutdown complete.");
        }));

        try (reader) {
            while (reader.hasNext()) {
                orchestrator.fanOut(reader.next(), sinks);
            }
        }
    }

    /**
     * Creates a RetryExecutor based on the sink configuration.
     * Uses default values if not explicitly configured.
     */
    private static RetryExecutor createRetryExecutor(AppConfig.SinkConfig sinkConfig) {
        return new RetryExecutor(
            sinkConfig.maxRetries,
            sinkConfig.retryInitialDelayMs,
            sinkConfig.retryMaxDelayMs,
            sinkConfig.retryBackoffMultiplier,
            sinkConfig.retryUseJitter
        );
    }
}

