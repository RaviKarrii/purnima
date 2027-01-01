package com.example.purnima.cache;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Per-entry tracking metadata and the bounded operation trace. */
class TtlCacheTrackingTest {

    private static final class MutableClock extends Clock {
        final AtomicLong millis = new AtomicLong(1_000_000L);
        void advance(Duration d) { millis.addAndGet(d.toMillis()); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
    }

    @Test
    void traceRecordsMissHitAndComputesWithDuration() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock, 50);

        cache.put("k", "v");                              // put is not traced
        assertEquals("v", cache.get("k"));                // HIT
        cache.get("absent");                              // MISS
        cache.computeIfAbsent("new", () -> {              // MISS + COMPUTE(duration)
            for (int i = 0; i < 1000; i++) Math.sqrt(i);
            return "value";
        });

        List<TtlCache.TraceEvent<String>> events = cache.trace(10);
        assertEquals(4, events.size(), "MISS, MISS, COMPUTE, HIT for the operations above");
        // newest first
        assertEquals(TtlCache.OP_COMPUTE, events.get(0).op());
        assertEquals("new", events.get(0).key());
        assertTrue(events.get(0).durationNanos() > 0, "compute duration must be recorded");
        assertEquals(TtlCache.OP_MISS, events.get(1).op());
        assertEquals("new", events.get(1).key());
        assertEquals(TtlCache.OP_MISS, events.get(2).op());
        assertEquals("absent", events.get(2).key());
        assertEquals(TtlCache.OP_HIT, events.get(3).op());
        assertEquals("k", events.get(3).key());
        assertEquals(0, events.get(3).durationNanos(), "hits carry no duration");
    }

    @Test
    void entriesTrackCreationLastAccessExpiryAndHits() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock, 50);
        long t0 = clock.millis.get();

        cache.put("k", "v");
        clock.advance(Duration.ofMinutes(10));
        cache.get("k");
        clock.advance(Duration.ofMinutes(5));
        cache.get("k");

        List<TtlCache.EntryInfo<String>> entries = cache.entries();
        assertEquals(1, entries.size());
        TtlCache.EntryInfo<String> info = entries.get(0);
        assertEquals("k", info.key());
        assertEquals(t0, info.createdAtMillis());
        assertEquals(t0 + Duration.ofMinutes(10).toMillis() + Duration.ofMinutes(5).toMillis(),
                info.lastAccessAtMillis(), "last access tracks the most recent hit");
        assertEquals(t0 + Duration.ofHours(1).toMillis(), info.expiresAtMillis());
        assertEquals(2, info.hits(), "per-entry hit count");
    }

    @Test
    void expiryIsTracedAndDropsTheEntry() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofMinutes(30), clock, 50);
        cache.put("k", "v");
        clock.advance(Duration.ofMinutes(31));

        cache.get("k");
        assertEquals(0, cache.entries().size());
        TtlCache.TraceEvent<String> newest = cache.trace(1).get(0);
        assertEquals(TtlCache.OP_EXPIRE, newest.op());
        assertEquals("k", newest.key());
    }

    @Test
    void evictionIsTracedWhenTheCacheIsFull() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(2, Duration.ofHours(1), clock, 50);
        cache.put("a", "1");
        cache.put("b", "2");
        cache.put("c", "3"); // evicts "a" (LRU)

        boolean evictSeen = cache.trace(10).stream()
                .anyMatch(e -> TtlCache.OP_EVICT.equals(e.op()) && "a".equals(e.key()));
        assertTrue(evictSeen, "EVICT event for the dropped key");
        assertEquals(1, cache.stats().evictions());
    }

    @Test
    void traceBufferIsBoundedAndNewestFirst() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock, 3);

        for (int i = 0; i < 6; i++) {
            clock.advance(Duration.ofSeconds(1));
            cache.get("k" + i); // each is a MISS
        }

        List<TtlCache.TraceEvent<String>> trace = cache.trace(10);
        assertEquals(3, trace.size(), "ring buffer capped at trace-size");
        assertEquals("k5", trace.get(0).key(), "newest first");
        assertEquals("k3", trace.get(2).key(), "oldest retained event");
        assertEquals(3, cache.traceSize());
    }

    @Test
    void clearIsTraced() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock, 10);
        cache.put("a", "1");
        cache.clear();
        TtlCache.TraceEvent<String> newest = cache.trace(1).get(0);
        assertEquals(TtlCache.OP_CLEAR, newest.op());
        assertNotNull(newest);
    }

    @Test
    void zeroTraceSizeDisablesTracing() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock, 0);
        cache.get("k");
        cache.put("k", "v");
        cache.get("k");
        assertTrue(cache.trace(5).isEmpty());
        assertEquals(0, cache.traceSize());
    }
}