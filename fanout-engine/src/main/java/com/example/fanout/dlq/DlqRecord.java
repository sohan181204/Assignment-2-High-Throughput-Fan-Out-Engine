package com.example.fanout.dlq;

import com.example.fanout.model.SinkType;
import com.example.fanout.model.SourceRecord;

import java.time.Instant;

public record DlqRecord(
    SinkType sinkType,
    SourceRecord record,
    String error,
    Instant timestamp
) {}

