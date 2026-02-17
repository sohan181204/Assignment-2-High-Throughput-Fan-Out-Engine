package com.example.fanout;

import com.example.fanout.metrics.MetricsCollector;
import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.model.SourceRecord;
import com.example.fanout.orchestrator.FanOutOrchestrator;
import com.example.fanout.sink.Sink;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class OrchestratorIntegrationTest {

    @Test
    void orchestratorProcessesRecord() {
        MetricsCollector metrics = new MetricsCollector();
        FanOutOrchestrator orchestrator =
            new FanOutOrchestrator(metrics, 100);

        Sink<String> mockSink = new Sink<>() {
            public SinkType type() { return SinkType.REST; }
            public SinkResult send(String payload) {
                return SinkResult.SUCCESS;
            }
        };

        SourceRecord record =
            new SourceRecord("1", Map.of("name","Alice"));

        orchestrator.fanOut(record, List.of(mockSink));
        
        // Allow time for async processing
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        orchestrator.shutdown();
    }
}

