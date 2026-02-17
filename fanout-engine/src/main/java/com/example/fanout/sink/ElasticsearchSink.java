package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.throttle.RateLimiter;

/**
 * Elasticsearch sink with rate limiting and configurable retry support.
 */
public class ElasticsearchSink implements Sink<String> {

    private final RateLimiter limiter;
    private final RetryExecutor retryExecutor;

    public ElasticsearchSink(RateLimiter limiter, RetryExecutor retryExecutor) {
        this.limiter = limiter;
        this.retryExecutor = retryExecutor;
    }

    @Override
    public SinkType type() {
        return SinkType.ELASTICSEARCH;
    }

    @Override
    public SinkResult send(String payload) throws Exception {
        limiter.acquire();
        
        // Execute with retry support
        return retryExecutor.executeWithRetry(
            () -> {
                // Simulate Elasticsearch indexing
                Thread.sleep(15);
                
                // Simulate occasional failures (1% failure rate)
                if (Math.random() < 0.01) {
                    throw new RuntimeException("Elasticsearch indexing failed");
                }
                
                return SinkResult.SUCCESS;
            },
            type(),
            null
        );
    }

    /**
     * Returns the rate limiter for this sink.
     */
    public RateLimiter getRateLimiter() {
        return limiter;
    }

    /**
     * Returns the retry executor for this sink.
     */
    public RetryExecutor getRetryExecutor() {
        return retryExecutor;
    }
}

