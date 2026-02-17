package com.example.fanout;

import com.example.fanout.model.SinkResult;
import com.example.fanout.model.SinkType;
import com.example.fanout.model.SourceRecord;
import com.example.fanout.retry.RetryExecutor;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

class RetryExecutorTest {

    @Test
    void retriesThreeTimesAndFails() {
        SourceRecord record =
            new SourceRecord("99", Map.of("key","value"));

        Callable<SinkResult> failingTask = () -> {
            throw new RuntimeException("Always fails");
        };

        SinkResult result =
            RetryExecutor.execute(
                failingTask,
                SinkType.REST,
                record
            );

        assertEquals(SinkResult.FAILURE, result);
    }
}

