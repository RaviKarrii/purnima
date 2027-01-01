package com.example.purnima.controller;

import com.example.purnima.cache.CalcCaches;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Cache diagnostics and control.
 *
 * <ul>
 *   <li>{@code GET /api/cache/stats} — configuration, hit/miss counters and entry counts for the
 *       panchang and muhurta caches.</li>
 *   <li>{@code DELETE /api/cache} — empty both caches (next request recomputes).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/cache")
public class CacheController {

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return CalcCaches.stats();
    }

    /** Tracking: each cached entry with creation time, last access, expiry and hit count. */
    @GetMapping("/entries")
    public Map<String, Object> entries() {
        return CalcCaches.entries();
    }

    /** Tracing: the most recent cache operations (hit/miss/compute/expire/evict/clear), newest first. */
    @GetMapping("/trace")
    public List<Map<String, Object>> trace(@RequestParam(defaultValue = "50") int limit) {
        return CalcCaches.trace(Math.max(1, Math.min(limit, 500)));
    }

    @DeleteMapping
    public ResponseEntity<Map<String, Object>> clear() {
        CalcCaches.clear();
        return ResponseEntity.ok(CalcCaches.stats());
    }
}