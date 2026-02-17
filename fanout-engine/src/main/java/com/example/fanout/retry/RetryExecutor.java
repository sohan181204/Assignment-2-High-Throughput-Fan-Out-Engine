package com.example.fanout.retry;

import com.example.fanout.dlq.DlqRecord;
import com.example.fanout.dlq.DlqWriter;
import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.model.SourceRecord;

import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Retry executor with configurable max retries and exponential backoff.
 * Implements best practices for error handling:
 * - Configurable retry count (default 3)
 * - Exponential backoff with jitter to avoid thundering herd
 * - Records retry attempts for monitoring
 * - Sends failed records to DLQ after max retries exhausted
 */
public class RetryExecutor {

    /**
     * Default maximum number of retry attempts.
     */
    public static final int DEFAULT_MAX_RETRIES = 3;

    /**
     * Default initial delay in milliseconds for exponential backoff.
     */
    public static final long DEFAULT_INITIAL_DELAY_MS = 100;

    /**
     * Default maximum delay in milliseconds for exponential backoff.
     */
    public static final long DEFAULT_MAX_DELAY_MS = 5000;

    /**
     * Default exponential backoff multiplier.
     */
    public static final double DEFAULT_BACKOFF_MULTIPLIER = 2.0;

    private final int maxRetries;
    private final long initialDelayMs;
    private final long maxDelayMs;
    private final double backoffMultiplier;
    private final boolean useJitter;

    /**
     * Creates a RetryExecutor with default settings (3 retries, exponential backoff).
     */
    public RetryExecutor() {
        this(DEFAULT_MAX_RETRIES);
    }

    /**
     * Creates a RetryExecutor with custom max retries and default backoff settings.
     * 
     * @param maxRetries the maximum number of retry attempts (must be >= 0)
     */
    public RetryExecutor(int maxRetries) {
        this(maxRetries, DEFAULT_INITIAL_DELAY_MS, DEFAULT_MAX_DELAY_MS, 
             DEFAULT_BACKOFF_MULTIPLIER, true);
    }

    /**
     * Creates a RetryExecutor with fully configurable retry behavior.
     * 
     * @param maxRetries the maximum number of retry attempts (must be >= 0)
     * @param initialDelayMs the initial delay in milliseconds
     * @param maxDelayMs the maximum delay in milliseconds
     * @param backoffMultiplier the exponential backoff multiplier
     * @param useJitter whether to add random jitter to backoff times
     */
    public RetryExecutor(int maxRetries, long initialDelayMs, long maxDelayMs,
                        double backoffMultiplier, boolean useJitter) {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must be >= 0");
        }
        if (initialDelayMs < 0) {
            throw new IllegalArgumentException("initialDelayMs must be >= 0");
        }
        if (maxDelayMs < initialDelayMs) {
            throw new IllegalArgumentException("maxDelayMs must be >= initialDelayMs");
        }
        if (backoffMultiplier <= 0) {
            throw new IllegalArgumentException("backoffMultiplier must be > 0");
        }
        
        this.maxRetries = maxRetries;
        this.initialDelayMs = initialDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.backoffMultiplier = backoffMultiplier;
        this.useJitter = useJitter;
    }

    /**
     * Executes the task with retry logic.
     * 
     * @param task the callable task to execute
     * @param sinkType the type of sink being called
     * @param record the source record being processed
     * @return SinkResult.SUCCESS if successful, SinkResult.FAILURE otherwise
     */
    public static SinkResult execute(
            Callable<SinkResult> task,
            SinkType sinkType,
            SourceRecord record
    ) {
        return new RetryExecutor().executeWithRetry(task, sinkType, record);
    }

    /**
     * Executes the task with retry logic using this executor's configuration.
     * 
     * @param task the callable task to execute
     * @param sinkType the type of sink being called
     * @param record the source record being processed
     * @return SinkResult.SUCCESS if successful, SinkResult.FAILURE otherwise
     */
    public SinkResult executeWithRetry(
            Callable<SinkResult> task,
            SinkType sinkType,
            SourceRecord record
    ) {
        Exception lastError = null;
        
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                SinkResult result = task.call();
                
                // Success - return immediately
                if (result == SinkResult.SUCCESS) {
                    if (attempt > 0) {
                        System.out.printf("[%s] Succeeded after %d retries%n", 
                            sinkType, attempt);
                    }
                    return result;
                }
                
                // Non-success but no exception - treat as failure
                // Don't retry, send to DLQ immediately
                if (result == SinkResult.FAILURE) {
                    sendToDlq(sinkType, record, "Non-retryable failure: " + 
                        "Sink returned FAILURE");
                    return result;
                }
                
            } catch (Exception e) {
                lastError = e;
                
                // Check if we should retry
                if (attempt < maxRetries) {
                    long delay = calculateBackoff(attempt);
                    System.out.printf("[%s] Attempt %d failed: %s. Retrying in %dms...%n", 
                        sinkType, attempt + 1, e.getMessage(), delay);
                    
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        sendToDlq(sinkType, record, 
                            "Interrupted during retry backoff: " + e.getMessage());
                        return SinkResult.FAILURE;
                    }
                }
            }
        }
        
        // All retries exhausted
        String errorMessage = lastError != null ? 
            lastError.getMessage() : "Unknown error after " + maxRetries + " retries";
        System.out.printf("[%s] All %d retries exhausted. Error: %s%n", 
            sinkType, maxRetries, errorMessage);
        
        sendToDlq(sinkType, record, errorMessage);
        return SinkResult.FAILURE;
    }

    /**
     * Calculates the backoff delay using exponential backoff with optional jitter.
     * 
     * @param attempt the current attempt number (0-based)
     * @return the delay in milliseconds
     */
    private long calculateBackoff(int attempt) {
        // Exponential backoff: initialDelay * (multiplier ^ attempt)
        long delay = (long) (initialDelayMs * Math.pow(backoffMultiplier, attempt));
        
        // Cap at max delay
        delay = Math.min(delay, maxDelayMs);
        
        // Add jitter to avoid thundering herd (10-20% random variation)
        if (useJitter) {
            long jitterRange = delay / 10;
            if (jitterRange < 1) {
                jitterRange = 1;
            }
            long jitter = ThreadLocalRandom.current().nextLong(
                -jitterRange, jitterRange + 1
            );
            delay = Math.max(1, delay + jitter);
        }
        
        return delay;
    }

    /**
     * Sends a failed record to the Dead Letter Queue.
     */
    private void sendToDlq(SinkType sinkType, SourceRecord record, String errorMessage) {
        try {
            DlqWriter.write(
                new DlqRecord(
                    sinkType,
                    record,
                    errorMessage,
                    Instant.now()
                )
            );
        } catch (Exception e) {
            System.err.println("Failed to write to DLQ: " + e.getMessage());
        }
    }

    /**
     * Returns the configured maximum number of retries.
     * 
     * @return the maximum number of retries
     */
    public int getMaxRetries() {
        return maxRetries;
    }

    /**
     * Returns the initial delay in milliseconds.
     * 
     * @return the initial delay in milliseconds
     */
    public long getInitialDelayMs() {
        return initialDelayMs;
    }

    /**
     * Returns the maximum delay in milliseconds.
     * 
     * @return the maximum delay in milliseconds
     */
    public long getMaxDelayMs() {
        return maxDelayMs;
    }

    /**
     * Returns the backoff multiplier.
     * 
     * @return the backoff multiplier
     */
    public double getBackoffMultiplier() {
        return backoffMultiplier;
    }

    /**
     * Returns whether jitter is enabled.
     * 
     * @return true if jitter is enabled, false otherwise
     */
    public boolean isUseJitter() {
        return useJitter;
    }

    @Override
    public String toString() {
        return String.format("RetryExecutor{maxRetries=%d, initialDelayMs=%d, " +
            "maxDelayMs=%d, backoffMultiplier=%.1f, useJitter=%s}",
            maxRetries, initialDelayMs, maxDelayMs, backoffMultiplier, useJitter);
    }
}

