package com.example.purnima.cache;

import com.example.purnima.model.MuhurtaResult;
import com.example.purnima.model.PanchangResult;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Process-wide caches for the two expensive, highly reusable computations: panchang (five limbs)
 * and muhurta (auspicious timings). Both depend only on the calendar day, the location and the
 * timezone — never on the caller — so one calculation per city-day is enough for everyone asking.
 *
 * <p><b>Location bucketing.</b> Coordinates are rounded to a configurable grid (default 0.1 degrees,
 * roughly 11 km) so a city and its suburbs share one cache entry; sunrise shifts by only seconds
 * across that grid, which is well inside the tolerances of a panchang or muhurta reading.
 *
 * <p><b>Freshness.</b> Entries expire after {@code purnima.cache.ttl-seconds} (default 6 hours =
 * 21600 s). A panchang result for a date is fixed once computed, so the TTL only bounds memory and
 * picks up code/config changes; the day itself is part of the cache key, so a new day never
 * serves yesterday's result.
 *
 * <p>Configuration (system property, or environment variable where shown):
 * <ul>
 *   <li>{@code purnima.cache.enabled} / {@code PURNIMA_CACHE_ENABLED} — default {@code true}</li>
 *   <li>{@code purnima.cache.ttl-seconds} / {@code PURNIMA_CACHE_TTL_SECONDS} — default 21600</li>
 *   <li>{@code purnima.cache.max-entries} / {@code PURNIMA_CACHE_MAX_ENTRIES} — default 5000</li>
 *   <li>{@code purnima.cache.grid-degrees} / {@code PURNIMA_CACHE_GRID_DEGREES} — default 0.1</li>
 * </ul>
 */
public final class CalcCaches {

    public static final String ENABLED_PROPERTY = "purnima.cache.enabled";
    public static final String TTL_PROPERTY = "purnima.cache.ttl-seconds";
    public static final String MAX_ENTRIES_PROPERTY = "purnima.cache.max-entries";
    public static final String GRID_PROPERTY = "purnima.cache.grid-degrees";

    private static final boolean ENABLED = booleanSetting(ENABLED_PROPERTY, "PURNIMA_CACHE_ENABLED", true);
    private static final long TTL_SECONDS = Math.min(
            positive(longSetting(TTL_PROPERTY, "PURNIMA_CACHE_TTL_SECONDS", 21600L), 21600L),
            365L * 24 * 3600);
    private static final int MAX_ENTRIES = (int) Math.min(
            positive(longSetting(MAX_ENTRIES_PROPERTY, "PURNIMA_CACHE_MAX_ENTRIES", 5000L), 5000L),
            Integer.MAX_VALUE);
    private static final double GRID_DEGREES =
            nonNegative(doubleSetting(GRID_PROPERTY, "PURNIMA_CACHE_GRID_DEGREES", 0.1), 0.1);

    private static final TtlCache<String, PanchangResult> PANCHANG =
            new TtlCache<>(MAX_ENTRIES, Duration.ofSeconds(TTL_SECONDS), Clock.systemUTC());
    private static final TtlCache<String, MuhurtaResult> MUHURTA =
            new TtlCache<>(MAX_ENTRIES, Duration.ofSeconds(TTL_SECONDS), Clock.systemUTC());

    private CalcCaches() {
    }

    public static boolean enabled() {
        return ENABLED;
    }

    public static double gridDegrees() {
        return GRID_DEGREES;
    }

    // ------------------------------------------------------------------ keys

    /** Round a coordinate (lat or lon) onto the cache grid so nearby places share an entry. */
    public static double snap(double coordinate) {
        if (GRID_DEGREES <= 0) return coordinate;
        return Math.round(coordinate / GRID_DEGREES) * GRID_DEGREES;
    }

    /**
     * Panchang cache key for a day: the day, the snapped location, the timezone and the locale
     * (names in the response are localised, so different languages must not share an entry).
     */
    public static String panchangKey(LocalDateTime dateTime, double latitude, double longitude,
                                     ZoneId zoneId, Locale locale) {
        return "panchang|" + dateTime.toLocalDate()
                + '|' + snap(latitude)
                + '|' + snap(longitude)
                + '|' + zoneId.getId()
                + '|' + locale.toString();
    }

    /** Muhurta cache key for a day: the day, the snapped location, the timezone and the locale. */
    public static String muhurtaKey(LocalDate date, double latitude, double longitude,
                                    ZoneId zoneId, Locale locale) {
        return "muhurta|" + date
                + '|' + snap(latitude)
                + '|' + snap(longitude)
                + '|' + zoneId.getId()
                + '|' + locale.toString();
    }

    // ------------------------------------------------------------- accessors

    /** Return the cached panchang for the key, or compute and store it when missing. */
    public static PanchangResult panchang(String key, java.util.function.Supplier<PanchangResult> supplier) {
        if (!ENABLED) return supplier.get();
        return PANCHANG.computeIfAbsent(key, supplier);
    }

    /**
     * Return the cached muhurta for the key, or compute and store it when missing.
     *
     * <p>MuhurtaResult is a mutable bean (setters on every field), so the cache never hands a
     * shared instance out: the stored copy is private and every caller receives its own shallow
     * copy. Mutating a result therefore cannot poison the cache for the next caller.
     */
    public static MuhurtaResult muhurta(String key, java.util.function.Supplier<MuhurtaResult> supplier) {
        if (!ENABLED) return supplier.get();
        MuhurtaResult cached = MUHURTA.get(key);
        if (cached != null) return cached.copy();
        MuhurtaResult fresh = supplier.get();
        MUHURTA.put(key, fresh.copy());
        return fresh;
    }

    /**
     * A panchang result is cached keyed by snapped coordinates, but the caller's exact request
     * (place name, precise coordinates, timestamp) is echoed back. Copy the cached lists into a
     * result that carries the requested labels.
     */
    public static PanchangResult relabel(PanchangResult cached, LocalDateTime dateTime,
                                         double latitude, double longitude, String placeName) {
        // Fresh list copies: a caller sorting or appending to the response lists must not be able
        // to mutate the cached computation. The list elements are immutable value objects.
        return new PanchangResult(dateTime, latitude, longitude, placeName,
                cached.getSunrise(), cached.getSunset(), cached.getMoonrise(), cached.getMoonset(),
                copyOf(cached.getTithi()), cached.getVara(), copyOf(cached.getNakshatra()),
                copyOf(cached.getYoga()), copyOf(cached.getKarana()), cached.getMuhurta());
    }

    private static <T> java.util.List<T> copyOf(java.util.List<T> source) {
        return source == null ? null : new java.util.ArrayList<>(source);
    }

    /** Snapshot of both caches for diagnostics and the /api/cache endpoints. */
    public static Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", ENABLED);
        out.put("ttlSeconds", TTL_SECONDS);
        out.put("maxEntries", MAX_ENTRIES);
        out.put("gridDegrees", GRID_DEGREES);
        out.put("panchang", PANCHANG.stats());
        out.put("muhurta", MUHURTA.stats());
        return out;
    }

    /** Empty both caches and reset their counters. */
    public static void clear() {
        PANCHANG.clear();
        MUHURTA.clear();
    }

    // ------------------------------------------------------------- settings

    private static boolean booleanSetting(String property, String env, boolean fallback) {
        String raw = setting(property, env);
        return raw == null || raw.isBlank() ? fallback : Boolean.parseBoolean(raw.trim());
    }

    private static long longSetting(String property, String env, long fallback) {
        String raw = setting(property, env);
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Reject zero/negative settings: a 0-second TTL or a 0-entry cache is almost certainly a typo. */
    private static long positive(long value, long fallback) {
        return value > 0 ? value : fallback;
    }

    private static double nonNegative(double value, double fallback) {
        return Double.isFinite(value) && value >= 0 ? value : fallback;
    }

    private static double doubleSetting(String property, String env, double fallback) {
        String raw = setting(property, env);
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String setting(String property, String env) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) value = System.getenv(env);
        return value;
    }
}