package com.example.purnima.cache;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Bounded, time-to-live in-memory cache with access-order eviction.
 *
 * <p>Written for expensive ephemeris results: a value is computed once per key, then reused until
 * it expires (TTL) or is evicted because the cache is full (least-recently-used goes first).
 * Lookups and writes are synchronised on an internal {@link LinkedHashMap}; computation runs
 * outside the lock so one slow calculation does not block other keys.
 */
public final class TtlCache<K, V> {

    /** Point-in-time counters for the cache. */
    public record Stats(long hits, long misses, long entries, long evictions, long expired) {
    }

    private record CacheEntry<V>(V value, long expiresAtMillis) {
    }

    private final int maxEntries;
    private final long ttlMillis;
    private final Clock clock;
    private final LinkedHashMap<K, CacheEntry<V>> map;
    private long hits;
    private long misses;
    private long evictions;
    private long expired;

    public TtlCache(int maxEntries, Duration ttl) {
        this(maxEntries, ttl, Clock.systemUTC());
    }

    public TtlCache(int maxEntries, Duration ttl, Clock clock) {
        if (maxEntries <= 0) throw new IllegalArgumentException("maxEntries must be positive");
        if (ttl == null || ttl.isNegative() || ttl.isZero()) throw new IllegalArgumentException("ttl must be positive");
        this.maxEntries = maxEntries;
        this.ttlMillis = ttl.toMillis();
        this.clock = Objects.requireNonNull(clock, "clock");
        this.map = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                boolean evict = size() > TtlCache.this.maxEntries;
                if (evict) evictions++;
                return evict;
            }
        };
    }

    /** Return the cached value, or null when absent or expired. */
    public synchronized V get(K key) {
        CacheEntry<V> entry = map.get(key);
        if (entry == null) {
            misses++;
            return null;
        }
        if (entry.expiresAtMillis() <= clock.millis()) {
            map.remove(key);
            expired++;
            misses++;
            return null;
        }
        hits++;
        return entry.value();
    }

    /** Store a value under the key, refreshing its expiry. */
    public synchronized void put(K key, V value) {
        map.put(key, new CacheEntry<>(value, clock.millis() + ttlMillis));
    }

    /**
     * Return the cached value, computing it once on a miss. The supplier runs outside the lock: two
     * simultaneous misses may both compute, but neither blocks unrelated keys.
     */
    public V computeIfAbsent(K key, Supplier<V> supplier) {
        V cached = get(key);
        if (cached != null) return cached;
        V value = supplier.get();
        if (value != null) put(key, value);
        return value;
    }

    /** Drop every entry and zero the counters, keeping the configured bounds. */
    public synchronized void clear() {
        map.clear();
        hits = misses = evictions = expired = 0;
    }

    public synchronized Stats stats() {
        return new Stats(hits, misses, map.size(), evictions, expired);
    }

    public int maxEntries() {
        return maxEntries;
    }

    public Duration ttl() {
        return Duration.ofMillis(ttlMillis);
    }
}