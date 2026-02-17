package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.throttle.RateLimiter;

import java.util.concurrent.Callable;

/**
 * REST sink with rate limiting and configurable retry support.
 */
public class RestSink implements Sink<String> {

    private final RateLimiter limiter;
    private final RetryExecutor retryExecutor;

    public RestSink(RateLimiter limiter, RetryExecutor retryExecutor) {
        this.limiter = limiter;
        this.retryExecutor = retryExecutor;
    }

    @Override
    public SinkType type() {
        return SinkType.REST;
    }

    @Override
    public SinkResult send(String payload) throws Exception {
        limiter.acquire();
        
        // Execute with retry support
        return retryExecutor.executeWithRetry(
            () -> {
                // Simulate HTTP call
                Thread.sleep(20);
                
                // Simulate occasional failures (2% failure rate)
                if (Math.random() < 0.02) {
                    throw new RuntimeException("HTTP request failed");
                }
                
                return SinkResult.SUCCESS;
            },
            type(),
            null  // Record will be passed by RetryExecutor in actual flow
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

