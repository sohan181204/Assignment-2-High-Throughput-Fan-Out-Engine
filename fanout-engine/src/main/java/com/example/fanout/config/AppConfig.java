package com.example.fanout.config;

import java.util.Map;

/**
 * Application configuration for the fan-out engine.
 * Supports configurable rate limits and retry settings per sink.
 */
public class AppConfig {

    public InputConfig input;
    public QueueConfig queue;
    public Map<String, SinkConfig> sinks;

    /**
     * Input configuration specifying the data source.
     */
    public static class InputConfig {
        public String type;
        public String path;
        // Fixed-width specific configuration
        public int[] columnWidths;  // e.g., [10, 20, 15, 8]
        public String[] columnNames; // optional column names
    }

    /**
     * Queue configuration for backpressure control.
     */
    public static class QueueConfig {
        public int size;
    }

    /**
     * Sink configuration including rate limiting and retry settings.
     */
    public static class SinkConfig {
        public boolean enabled;
        public int rateLimit;  // requests per second
        
        // Retry configuration (optional - defaults will be used if not specified)
        public int maxRetries = 3;           // max retry attempts
        public long retryInitialDelayMs = 100;  // initial delay for exponential backoff
        public long retryMaxDelayMs = 5000;     // max delay cap for exponential backoff
        public double retryBackoffMultiplier = 2.0;  // exponential backoff multiplier
        public boolean retryUseJitter = true;   // add random jitter to avoid thundering herd
    }
}

