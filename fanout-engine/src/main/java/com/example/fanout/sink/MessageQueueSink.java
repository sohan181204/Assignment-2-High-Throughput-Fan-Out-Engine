package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.throttle.RateLimiter;

/**
 * Message Queue sink with rate limiting and configurable retry support.
 */
public class MessageQueueSink implements Sink<String> {

    private final RateLimiter limiter;
    private final RetryExecutor retryExecutor;

    public MessageQueueSink(RateLimiter limiter, RetryExecutor retryExecutor) {
        this.limiter = limiter;
        this.retryExecutor = retryExecutor;
    }

    @Override
    public SinkType type() {
        return SinkType.MQ;
    }

    @Override
    public SinkResult send(String payload) throws Exception {
        limiter.acquire();
        
        // Execute with retry support
        return retryExecutor.executeWithRetry(
            () -> {
                // Simulate MQ send
                Thread.sleep(5);
                
                // MQ is generally reliable, but we keep retry for edge cases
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

