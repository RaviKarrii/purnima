package com.example.purnima.cache;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-process ring buffer of recent HTTP requests, for the admin dashboard.
 *
 * <p>Keeps the last {@code purnima.request-trace.size} requests (default 200, env
 * {@code PURNIMA_REQUEST_TRACE_SIZE}) with method, path, query, status and duration. Only the
 * shape of the call is stored — no headers, no API keys, no client address.
 */
public final class RequestTrace {

    private static final String SIZE_PROPERTY = "purnima.request-trace.size";
    private static final int MAX_EVENTS = (int) Math.max(0, Math.min(10_000,
            longSetting(System.getProperty(SIZE_PROPERTY),
                    System.getenv("PURNIMA_REQUEST_TRACE_SIZE"), 200L)));

    private static final int MAX_QUERY_LENGTH = 200;

    /** One recorded request. {@code query} is truncated to 200 characters. */
    public record Entry(long timestampMillis, String method, String path, String query,
                        int status, long durationMillis) {
    }

    private static final Deque<Entry> RING = new ArrayDeque<>(Math.max(1, MAX_EVENTS));
    private static long totalRequests;

    private RequestTrace() {
    }

    public static synchronized void record(String method, String path, String query, int status, long durationMillis) {
        if (MAX_EVENTS == 0) return;
        totalRequests++;
        if (RING.size() >= MAX_EVENTS) RING.removeFirst();
        String q = query == null ? null
                : (query.length() > MAX_QUERY_LENGTH ? query.substring(0, MAX_QUERY_LENGTH) + "…" : query);
        RING.addLast(new Entry(System.currentTimeMillis(), method, path, q, status, durationMillis));
    }

    /** Recent requests, newest first. */
    public static synchronized List<Entry> recent(int limit) {
        int want = Math.max(1, Math.min(limit, RING.size()));
        List<Entry> out = new ArrayList<>(want);
        java.util.Iterator<Entry> it = RING.descendingIterator();
        while (it.hasNext() && out.size() < want) out.add(it.next());
        return out;
    }

    public static synchronized void clear() {
        RING.clear();
        totalRequests = 0;
    }

    public static synchronized Map<String, Object> snapshot(int limit) {
        List<Entry> entries = recent(limit);
        long errorCount = 0;
        for (Entry e : entries) if (e.status() >= 400) errorCount++;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalRequests", totalRequests);
        out.put("recorded", RING.size());
        out.put("maxEvents", MAX_EVENTS);
        out.put("errorsInView", errorCount);
        out.put("requests", entries);
        return out;
    }

    private static long longSetting(String property, String env, long fallback) {
        String raw = property != null && !property.isBlank() ? property : env;
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}