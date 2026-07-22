package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * In-memory store for orders progressing through the stateful TMF622
 * lifecycle (create → enrich → submit). Entries expire after a generous
 * idle window so demo sessions never leak memory.
 */
@Component
public class OrderStore {

    private static final Duration ENTRY_TTL = Duration.ofMinutes(60);
    private static final int MAX_ENTRIES = 5_000;

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    public void put(String id, ObjectNode payload) {
        if (entries.size() >= MAX_ENTRIES) {
            evictExpired();
        }
        entries.put(id, new Entry(payload, Instant.now()));
    }

    public Optional<ObjectNode> get(String id) {
        Entry entry = entries.get(id);
        if (entry == null) return Optional.empty();
        if (Duration.between(entry.touchedAt, Instant.now()).compareTo(ENTRY_TTL) > 0) {
            entries.remove(id);
            return Optional.empty();
        }
        return Optional.of(entry.payload);
    }

    public ObjectNode getOrCompute(String id, Supplier<ObjectNode> factory) {
        return get(id).orElseGet(() -> {
            ObjectNode created = factory.get();
            put(id, created);
            return created;
        });
    }

    public int size() {
        return entries.size();
    }

    public Map<String, Instant> snapshotTouchedAt() {
        Map<String, Instant> snapshot = new java.util.LinkedHashMap<>();
        entries.forEach((k, v) -> snapshot.put(k, v.touchedAt));
        return snapshot;
    }

    private void evictExpired() {
        Instant cutoff = Instant.now().minus(ENTRY_TTL);
        entries.entrySet().removeIf(e -> e.getValue().touchedAt.isBefore(cutoff));
    }

    private record Entry(ObjectNode payload, Instant touchedAt) {}
}
