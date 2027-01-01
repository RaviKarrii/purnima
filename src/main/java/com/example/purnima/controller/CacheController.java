package com.example.purnima.controller;

import com.example.purnima.cache.CalcCaches;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @DeleteMapping
    public ResponseEntity<Map<String, Object>> clear() {
        CalcCaches.clear();
        return ResponseEntity.ok(CalcCaches.stats());
    }
}