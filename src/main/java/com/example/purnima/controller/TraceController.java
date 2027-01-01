package com.example.purnima.controller;

import com.example.purnima.cache.RequestTrace;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Request tracing: what the service was asked for, how fast it answered and what status it returned.
 *
 * <ul>
 *   <li>{@code GET /api/trace/requests?limit=50} — newest-first request log plus totals.</li>
 *   <li>{@code DELETE /api/trace/requests} — empty the log and reset the counter.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {

    @GetMapping("/requests")
    public Map<String, Object> requests(@RequestParam(defaultValue = "50") int limit) {
        return RequestTrace.snapshot(Math.max(1, Math.min(limit, 500)));
    }

    @DeleteMapping("/requests")
    public Map<String, Object> clearRequests() {
        RequestTrace.clear();
        return RequestTrace.snapshot(1);
    }
}