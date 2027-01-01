package com.example.purnima.cache;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Bounded, time-to-live in-memory cache with access-order eviction, per-entry tracking metadata
 * and a bounded operation trace.
 *
 * <p>Written for expensive ephemeris results: a value is computed once per key, then reused until
 * it expires (TTL) or is evicted because the cache is full (least-recently-used goes first).
 * Lookups and writes are synchronised on an internal {@link LinkedHashMap}; computation runs
 * outside the lock so one slow calculation does not block other keys.
 *
 * <p>Tracking: every entry records when it was created, when it was last accessed and how many
 * times it was served ({@link EntryInfo}). Tracing: every operation (hit, miss, compute with
 * duration, expiry, eviction, clear) is appended to a bounded ring buffer ({@link TraceEvent})
 * that forgets the oldest events first.
 */
public final class TtlCache<K, V> {

    /** Point-in-time counters for the cache. */
    public record Stats(long hits, long misses, long entries, long evictions, long expired) {
    }

    /** Tracking metadata for one cached entry. */
    public record EntryInfo<K>(K key, long createdAtMillis, long lastAccessAtMillis,
                               long expiresAtMillis, long hits) {
    }

    /** One traced cache operation. {@code durationNanos} is non-zero only for {@code COMPUTE}. */
    public record TraceEvent<K>(long timestampMillis, String op, K key, long durationNanos) {
    }

    public static final String OP_HIT = "HIT";
    public static final String OP_MISS = "MISS";
    public static final String OP_COMPUTE = "COMPUTE";
    public static final String OP_EXPIRE = "EXPIRE";
    public static final String OP_EVICT = "EVICT";
    public static final String OP_CLEAR = "CLEAR";

    public static final int DEFAULT_TRACE_SIZE = 200;

    private static final class CacheEntry<V> {
        final V value;
        final long createdAtMillis;
        final long expiresAtMillis;
        long lastAccessAtMillis;
        long hits;

        CacheEntry(V value, long createdAtMillis, long expiresAtMillis) {
            this.value = value;
            this.createdAtMillis = createdAtMillis;
            this.expiresAtMillis = expiresAtMillis;
            this.lastAccessAtMillis = createdAtMillis;
        }
    }

    private final int maxEntries;
    private final long ttlMillis;
    private final Clock clock;
    private final int traceSize;
    private final LinkedHashMap<K, CacheEntry<V>> map;
    private final Deque<TraceEvent<K>> trace;
    private long hits;
    private long misses;
    private long evictions;
    private long expired;

    public TtlCache(int maxEntries, Duration ttl) {
        this(maxEntries, ttl, Clock.systemUTC(), DEFAULT_TRACE_SIZE);
    }

    public TtlCache(int maxEntries, Duration ttl, Clock clock) {
        this(maxEntries, ttl, clock, DEFAULT_TRACE_SIZE);
    }

    public TtlCache(int maxEntries, Duration ttl, Clock clock, int traceSize) {
        if (maxEntries <= 0) throw new IllegalArgumentException("maxEntries must be positive");
        if (ttl == null || ttl.isNegative() || ttl.isZero()) throw new IllegalArgumentException("ttl must be positive");
        this.maxEntries = maxEntries;
        this.ttlMillis = ttl.toMillis();
        this.clock = Objects.requireNonNull(clock, "clock");
        this.traceSize = Math.max(0, traceSize);
        this.trace = new ArrayDeque<>(Math.max(1, this.traceSize));
        this.map = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                boolean evict = size() > TtlCache.this.maxEntries;
                if (evict) {
                    evictions++;
                    record(OP_EVICT, eldest.getKey(), 0L);
                }
                return evict;
            }
        };
    }

    /** Return the cached value, or null when absent or expired. */
    public synchronized V get(K key) {
        CacheEntry<V> entry = map.get(key);
        if (entry == null) {
            misses++;
            record(OP_MISS, key, 0L);
            return null;
        }
        long now = clock.millis();
        if (entry.expiresAtMillis <= now) {
            map.remove(key);
            expired++;
            misses++;
            record(OP_EXPIRE, key, 0L);
            return null;
        }
        hits++;
        entry.hits++;
        entry.lastAccessAtMillis = now;
        record(OP_HIT, key, 0L);
        return entry.value;
    }

    /** Store a value under the key, refreshing its expiry. */
    public synchronized void put(K key, V value) {
        long now = clock.millis();
        map.put(key, new CacheEntry<>(value, now, now + ttlMillis));
    }

    /**
     * Return the cached value, computing it once on a miss. The supplier runs outside the lock: two
     * simultaneous misses may both compute, but neither blocks unrelated keys. The computation is
     * traced as a {@code COMPUTE} event carrying its duration in nanoseconds.
     */
    public V computeIfAbsent(K key, Supplier<V> supplier) {
        V cached = get(key);
        if (cached != null) return cached;
        long start = System.nanoTime();
        V value = supplier.get();
        long elapsed = System.nanoTime() - start;
        if (value != null) put(key, value);
        synchronized (this) {
            record(OP_COMPUTE, key, elapsed);
        }
        return value;
    }

    /** Drop every entry and zero the counters, keeping the configured bounds. */
    public synchronized void clear() {
        map.clear();
        hits = misses = evictions = expired = 0;
        record(OP_CLEAR, null, 0L);
    }

    public synchronized Stats stats() {
        return new Stats(hits, misses, map.size(), evictions, expired);
    }

    /** Tracking snapshot of every cached entry, oldest insertion first. */
    public synchronized List<EntryInfo<K>> entries() {
        List<EntryInfo<K>> out = new ArrayList<>(map.size());
        for (Map.Entry<K, CacheEntry<V>> e : map.entrySet()) {
            CacheEntry<V> v = e.getValue();
            out.add(new EntryInfo<>(e.getKey(), v.createdAtMillis, v.lastAccessAtMillis, v.expiresAtMillis, v.hits));
        }
        return out;
    }

    /** Most recent traced operations, newest first, capped at {@code limit}. */
    public synchronized List<TraceEvent<K>> trace(int limit) {
        int want = Math.max(1, Math.min(limit, trace.size()));
        List<TraceEvent<K>> out = new ArrayList<>(want);
        Iterator<TraceEvent<K>> it = trace.descendingIterator();
        while (it.hasNext() && out.size() < want) out.add(it.next());
        return out;
    }

    /** Record a traced operation, dropping the oldest event when the ring buffer is full. */
    private void record(String op, K key, long durationNanos) {
        if (traceSize == 0) return;
        if (trace.size() >= traceSize) trace.removeFirst();
        trace.addLast(new TraceEvent<>(clock.millis(), op, key, durationNanos));
    }

    public int maxEntries() {
        return maxEntries;
    }

    public Duration ttl() {
        return Duration.ofMillis(ttlMillis);
    }

    public int traceSize() {
        return traceSize;
    }
}