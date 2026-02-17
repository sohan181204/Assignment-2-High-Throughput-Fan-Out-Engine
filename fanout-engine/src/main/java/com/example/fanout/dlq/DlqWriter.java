package com.example.fanout.dlq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class DlqWriter {

    private static final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private static final ConcurrentHashMap<String, ReentrantLock> locks =
            new ConcurrentHashMap<>();

    public static void write(DlqRecord record) {
        try {
            Files.createDirectories(Path.of("dlq"));
            String fileName = "dlq/" + record.sinkType().name().toLowerCase() + "-dlq.jsonl";

            locks.computeIfAbsent(fileName, k -> new ReentrantLock()).lock();

            try (BufferedWriter writer =
                         Files.newBufferedWriter(
                                 Path.of(fileName),
                                 StandardOpenOption.CREATE,
                                 StandardOpenOption.APPEND)) {

                writer.write(mapper.writeValueAsString(record));
                writer.newLine();
            } finally {
                locks.get(fileName).unlock();
            }
        } catch (IOException e) {
            // DLQ must never crash the system
            System.err.println("DLQ WRITE FAILED: " + e.getMessage());
        }
    }
}

