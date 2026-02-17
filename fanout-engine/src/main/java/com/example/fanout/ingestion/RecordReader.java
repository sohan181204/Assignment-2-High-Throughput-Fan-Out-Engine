package com.example.fanout.ingestion;

import com.example.fanout.model.SourceRecord;

public interface RecordReader extends AutoCloseable {
    boolean hasNext();
    SourceRecord next();
}

