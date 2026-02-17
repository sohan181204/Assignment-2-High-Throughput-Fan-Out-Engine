package com.example.fanout.throttle;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Token Bucket rate limiter for smooth, configurable rate limiting.
 * Provides per-second rate limiting with fine-grained control.
 * 
 * @param permitsPerSecond The maximum number of permits per second
 */
public class RateLimiter {

    private final long permitsPerSecond;
    private final AtomicLong availableTokens;
    private final long maxBurstSeconds;
    private final ScheduledExecutorService scheduler;
    private final Object lock = new Object();

    /**
     * Creates a rate limiter with the specified permits per second.
     * 
     * @param permitsPerSecond Number of requests allowed per second (e.g., 50 for REST, 1000 for DB)
     */
    public RateLimiter(long permitsPerSecond) {
        this(permitsPerSecond, 1);
    }

    /**
     * Creates a rate limiter with the specified permits per second and burst capacity.
     * 
     * @ permitsPerSecond Number of requests allowed per second
     * @param maxBurstSeconds Number of seconds of burst capacity (allows momentary burst)
     */
    public RateLimiter(long permitsPerSecond, long maxBurstSeconds) {
        this.permitsPerSecond = permitsPerSecond;
        this.maxBurstSeconds = maxBurstSeconds;
        
        // Initialize with burst capacity
        this.availableTokens = new AtomicLong(permitsPerSecond * maxBurstSeconds);
        
        // Create scheduler for token replenishment
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rate-limiter-replenisher");
            t.setDaemon(true);
            return t;
        });
        
        // Replenish tokens smoothly - add tokens every 100ms for smooth rate limiting
        long tokensPerTick = permitsPerSecond / 10;
        if (tokensPerTick < 1) {
            tokensPerTick = 1;
        }
        
        scheduler.scheduleAtFixedRate(
            this::replenishTokens,
            100,
            100,
            TimeUnit.MILLISECONDS
        );
    }

    /**
     * Replenishes tokens based on elapsed time.
     * This method is called periodically to add tokens smoothly.
     */
    private void replenishTokens() {
        synchronized (lock) {
            long current = availableTokens.get();
            long maxTokens = permitsPerSecond * maxBurstSeconds;
            
            // Calculate how many tokens to add (10 tokens per 100ms = permitsPerSecond per second)
            long tokensToAdd = permitsPerSecond / 10;
            if (tokensToAdd < 1) {
                tokensToAdd = 1;
            }
            
            long newTokens = Math.min(current + tokensToAdd, maxTokens);
            availableTokens.set(newTokens);
        }
    }

    /**
     * Acquires a permit, blocking if necessary until a permit is available.
     * 
     * @throws InterruptedException if interrupted while waiting
     */
    public void acquire() throws InterruptedException {
        acquire(1);
    }

    /**
     * Acquires the specified number of permits, blocking if necessary until all are available.
     * 
     * @param permits the number of permits to acquire
     * @throws InterruptedException if interrupted while waiting
     */
    public void acquire(long permits) throws InterruptedException {
        while (true) {
            long current = availableTokens.get();
            
            if (current >= permits) {
                if (availableTokens.compareAndSet(current, current - permits)) {
                    return;
                }
                // CAS failed, retry
                continue;
            }
            
            // Not enough tokens, wait a bit
            long waitTimeMs = ((permits - current) * 1000) / permitsPerSecond;
            if (waitTimeMs < 10) {
                waitTimeMs = 10; // Minimum wait
            }
            
            synchronized (lock) {
                try {
                    lock.wait(waitTimeMs);
                } catch (InterruptedException e) {
                    throw e;
                }
            }
        }
    }

    /**
     * Attempts to acquire a permit without blocking.
     * 
     * @return true if the permit was acquired, false otherwise
     */
    public boolean tryAcquire() {
        return tryAcquire(1);
    }

    /**
     * Attempts to acquire the specified number of permits without blocking.
     * 
     * @param permits the number of permits to acquire
     * @return true if all permits were acquired, false otherwise
     */
    public boolean tryAcquire(long permits) {
        long current = availableTokens.get();
        if (current >= permits) {
            return availableTokens.compareAndSet(current, current - permits);
        }
        return false;
    }

    /**
     * Attempts to acquire a permit within the specified timeout.
     * 
     * @param timeout the maximum time to wait
     * @param unit the time unit
     * @return true if the permit was acquired, false if the timeout expired
     * @throws InterruptedException if interrupted while waiting
     */
    public boolean tryAcquire(long timeout, TimeUnit unit) throws InterruptedException {
        return tryAcquire(1, timeout, unit);
    }

    /**
     * Attempts to acquire the specified number of permits within the specified timeout.
     * 
     * @param permits the number of permits to acquire
     * @param timeout the maximum time to wait
     * @param unit the time unit
     * @return true if all permits were acquired, false if the timeout expired
     * @throws InterruptedException if interrupted while waiting
     */
    public boolean tryAcquire(long permits, long timeout, TimeUnit unit) throws InterruptedException {
        long deadline = System.currentTimeMillis() + unit.toMillis(timeout);
        
        while (System.currentTimeMillis() < deadline) {
            long current = availableTokens.get();
            
            if (current >= permits) {
                if (availableTokens.compareAndSet(current, current - permits)) {
                    return true;
                }
                continue;
            }
            
            long waitTimeMs = ((permits - current) * 1000) / permitsPerSecond;
            long remainingTime = deadline - System.currentTimeMillis();
            
            if (waitTimeMs > remainingTime) {
                waitTimeMs = remainingTime;
            }
            
            if (waitTimeMs <= 0) {
                return false;
            }
            
            synchronized (lock) {
                try {
                    lock.wait(waitTimeMs);
                } catch (InterruptedException e) {
                    throw e;
                }
            }
        }
        
        return false;
    }

    /**
     * Returns the current number of available permits.
     * 
     * @return the number of available permits
     */
    public long availablePermits() {
        return availableTokens.get();
    }

    /**
     * Returns the rate limit (permits per second).
     * 
     * @return the configured permits per second
     */
    public long getRateLimit() {
        return permitsPerSecond;
    }

    /**
     * Shuts down the internal scheduler.
     */
    public void shutdown() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(1, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}

