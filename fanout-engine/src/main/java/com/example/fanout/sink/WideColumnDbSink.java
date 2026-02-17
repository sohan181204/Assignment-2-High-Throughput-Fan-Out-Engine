package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.throttle.RateLimiter;

import java.util.Map;

/**
 * Wide Column Database sink with rate limiting and configurable retry support.
 */
public class WideColumnDbSink implements Sink<Map<String, Object>> {

    private final RateLimiter limiter;
    private final RetryExecutor retryExecutor;

    public WideColumnDbSink(RateLimiter limiter, RetryExecutor retryExecutor) {
        this.limiter = limiter;
        this.retryExecutor = retryExecutor;
    }

    @Override
    public SinkType type() {
        return SinkType.DB;
    }

    @Override
    public SinkResult send(Map<String, Object> payload) throws Exception {
        limiter.acquire();
        
        // Execute with retry support
        return retryExecutor.executeWithRetry(
            () -> {
                // Simulate DB write
                Thread.sleep(2);
                
                // Simulate occasional failures (3% failure rate)
                if (Math.random() < 0.03) {
                    throw new RuntimeException("Database write failed");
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

