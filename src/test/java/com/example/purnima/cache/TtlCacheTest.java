package com.example.purnima.cache;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TtlCacheTest {

    /** Hand-driven clock so TTL expiry can be tested without sleeping. */
    private static final class MutableClock extends Clock {
        final AtomicLong millis = new AtomicLong(1_000_000L);

        void advance(Duration d) {
            millis.addAndGet(d.toMillis());
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
    }

    @Test
    void getAfterPutIsAHitUntilTtlExpires() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(6), clock);

        cache.put("k", "v");
        assertEquals("v", cache.get("k"));

        clock.advance(Duration.ofHours(5).plusMinutes(59));
        assertEquals("v", cache.get("k"), "still valid one minute before TTL");

        clock.advance(Duration.ofMinutes(2));
        assertNull(cache.get("k"), "expired after TTL");
        TtlCache.Stats stats = cache.stats();
        assertEquals(2, stats.hits(), "both probes before expiry are hits");
        assertEquals(1, stats.misses(), "the probe after expiry is a miss");
        assertEquals(1, stats.expired());
        assertEquals(0, stats.entries());
    }

    @Test
    void computeIfAbsentRunsTheSupplierExactlyOnce() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock);
        int[] calls = {0};

        String first = cache.computeIfAbsent("k", () -> "value-" + (++calls[0]));
        String second = cache.computeIfAbsent("k", () -> "value-" + (++calls[0]));
        String third = cache.computeIfAbsent("k", () -> "value-" + (++calls[0]));

        assertEquals("value-1", first);
        assertEquals("value-1", second);
        assertEquals("value-1", third);
        assertEquals(1, calls[0], "supplier must only run on a miss");
        assertEquals(2, cache.stats().hits());
        assertEquals(1, cache.stats().misses());
    }

    @Test
    void onceExpiredTheSupplierRunsAgain() {
        MutableClock clock = new MutableClock();
        TtlCache<String, Integer> cache = new TtlCache<>(10, Duration.ofMinutes(30), clock);
        int[] calls = {0};

        cache.computeIfAbsent("k", () -> ++calls[0]);
        clock.advance(Duration.ofMinutes(31));
        assertEquals(2, cache.computeIfAbsent("k", () -> ++calls[0]));
        assertEquals(2, calls[0]);
    }

    @Test
    void boundedSizeEvictsLeastRecentlyUsed() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(2, Duration.ofHours(1), clock);

        cache.put("a", "1");
        cache.put("b", "2");
        cache.get("a");            // "a" becomes most recently used, "b" is the LRU entry
        cache.put("c", "3");       // evicts "b"

        assertNull(cache.get("b"), "least recently used entry should be evicted");
        assertEquals("1", cache.get("a"));
        assertEquals("3", cache.get("c"));
        assertEquals(1, cache.stats().evictions());
        assertEquals(2, cache.stats().entries());
        assertEquals(2, cache.maxEntries());
        assertTrue(cache.ttl().equals(Duration.ofHours(1)));
    }

    @Test
    void clearEmptiesEntriesAndResetsCounters() {
        MutableClock clock = new MutableClock();
        TtlCache<String, String> cache = new TtlCache<>(10, Duration.ofHours(1), clock);
        cache.put("a", "1");
        cache.get("a");
        cache.get("missing");

        cache.clear();

        assertNull(cache.get("a"));
        TtlCache.Stats stats = cache.stats();
        assertEquals(0, stats.hits());
        assertEquals(1, stats.misses(), "only the post-clear miss is counted");
        assertEquals(0, stats.entries());
    }
}