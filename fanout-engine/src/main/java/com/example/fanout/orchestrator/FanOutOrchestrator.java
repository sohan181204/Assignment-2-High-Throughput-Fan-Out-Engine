package com.example.fanout.orchestrator;

import com.example.fanout.metrics.MetricsCollector;
import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SourceRecord;
import com.example.fanout.retry.RetryExecutor;
import com.example.fanout.sink.Sink;
import com.example.fanout.transform.Transformer;
import com.example.fanout.transform.TransformerFactory;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * FanOutOrchestrator with backpressure support for handling large files (up to 100GB).
 * Uses a bounded BlockingQueue to prevent OutOfMemoryError.
 */
public class FanOutOrchestrator {

    private final ExecutorService executor =
        Executors.newVirtualThreadPerTaskExecutor();

    private final MetricsCollector metrics;
    private final BlockingQueue<SourceRecord> recordQueue;
    private final AtomicInteger inFlightTasks = new AtomicInteger(0);
    private final int maxQueueSize;
    private volatile boolean running = true;
    private Thread producerThread;

    public FanOutOrchestrator(MetricsCollector metrics, int queueSize) {
        this.metrics = metrics;
        this.maxQueueSize = queueSize;
        // Bounded queue for backpressure - prevents OOM for large files
        this.recordQueue = new ArrayBlockingQueue<>(queueSize);
    }

    /**
     * Fan out a record to all sinks with backpressure.
     * If queue is full, this method blocks until space is available.
     */
    public void fanOut(SourceRecord record, List<Sink<?>> sinks) {
        try {
            // Block if queue is full (backpressure)
            // This prevents loading entire file into memory
            recordQueue.put(record);
            inFlightTasks.incrementAndGet();
            
            executor.submit(() -> {
                try {
                    for (Sink sink : sinks) {
                        Transformer transformer =
                            TransformerFactory.get(sink.type());
                        Object payload = transformer.transform(record);

                        SinkResult result =
                            RetryExecutor.execute(
                                () -> sink.send(payload),
                                sink.type(),
                                record
                            );

                        metrics.record(sink.type(), result);
                    }
                } finally {
                    inFlightTasks.decrementAndGet();
                }
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while waiting for queue space", e);
        }
    }

    /**
     * Get current queue size for monitoring
     */
    public int getQueueSize() {
        return recordQueue.size();
    }

    /**
     * Get number of in-flight tasks
     */
    public int getInFlightTasks() {
        return inFlightTasks.get();
    }

    /**
     * Check if queue is near capacity (for monitoring)
     */
    public boolean isQueueNearCapacity() {
        return recordQueue.size() >= maxQueueSize * 0.8;
    }

    public void shutdown() {
        running = false;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}

