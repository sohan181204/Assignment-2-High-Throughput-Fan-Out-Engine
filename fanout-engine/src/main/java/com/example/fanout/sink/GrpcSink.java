package com.example.fanout.sink;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.throttle.RateLimiter;

/**
 * gRPC sink with rate limiting and configurable retry support.
 */
public class GrpcSink implements Sink<byte[]> {

    private final RateLimiter limiter;
    private final RetryExecutor retryExecutor;

    public GrpcSink(RateLimiter limiter, RetryExecutor retryExecutor) {
        this.limiter = limiter;
        this.retryExecutor = retryExecutor;
    }

    @Override
    public SinkType type() {
        return SinkType.GRPC;
    }

    @Override
    public SinkResult send(byte[] payload) throws Exception {
        limiter.acquire();
        
        // Execute with retry support
        return retryExecutor.executeWithRetry(
            () -> {
                // Simulate gRPC call
                Thread.sleep(10);
                
                // Simulate occasional failures (1% failure rate)
                if (Math.random() < 0.01) {
                    throw new RuntimeException("gRPC call failed");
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

