# TODO: Dynamic Throttling, Backpressure, and Error Handling Implementation

## Phase 1: Dynamic Throttling (Token Bucket Algorithm)
- [x] 1.1 Upgrade RateLimiter.java to use Token Bucket algorithm

## Phase 2: Error Handling with Configurable Retries
- [x] 2.1 Update RetryExecutor.java with configurable max retries and exponential backoff
- [x] 2.2 Update AppConfig.java to include retry settings per sink

## Phase 3: Update Sink Implementations
- [x] 3.1 Update RestSink.java to accept retry config
- [x] 3.2 Update GrpcSink.java to accept retry config
- [x] 3.3 Update MessageQueueSink.java to accept retry config
- [x] 3.4 Update WideColumnDbSink.java to accept retry config
- [x] 3.5 Update ElasticsearchSink.java to accept retry config

## Phase 4: Update Main.java
- [x] 4.1 Pass retry config to all sinks

## Phase 5: Testing
- [x] 5.1 Run existing tests to verify no regressions
- [x] 5.2 Verify build compiles successfully

---

## Summary of Changes

### 1. Dynamic Throttling (RateLimiter.java)
- **Algorithm**: Token Bucket with smooth replenishment (10 ticks per second)
- **Configurable**: Each sink can have different rate limits (e.g., REST: 50 req/sec, DB: 1000 req/sec)
- **Features**: 
  - Burst capacity support
  - Try-acquire methods for non-blocking usage
  - Thread-safe implementation

### 2. Backpressure
- Already implemented in FanOutOrchestrator using ArrayBlockingQueue
- Prevents OOM for large files (up to 100GB)

### 3. Error Handling (RetryExecutor.java)
- **Max Retries**: Configurable (default 3)
- **Exponential Backoff**: Initial delay * (multiplier ^ attempt)
- **Jitter**: Random variation (10-20%) to avoid thundering herd
- **DLQ Integration**: Failed records sent to Dead Letter Queue after retries exhausted
- **Configurable per Sink**:
  - maxRetries: Number of retry attempts
  - retryInitialDelayMs: Initial delay in milliseconds
  - retryMaxDelayMs: Maximum delay cap
  - retryBackoffMultiplier: Exponential factor
  - retryUseJitter: Enable/disable random jitter

### 4. Configuration (AppConfig.java)
Each sink can now have custom retry settings:
```yaml
sinks:
  rest:
    enabled: true
    rateLimit: 50
    maxRetries: 3
    retryInitialDelayMs: 100
    retryMaxDelayMs: 5000
    retryBackoffMultiplier: 2.0
    retryUseJitter: true
```

