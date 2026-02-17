package com.example.fanout.transform;

import com.example.fanout.model.SourceRecord;

public interface Transformer<T> {
    T transform(SourceRecord record);
}

