package com.example.purnima;

import com.example.purnima.cache.RequestTrace;
import com.example.purnima.config.RequestTraceFilter;
import com.example.purnima.controller.TraceController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Request tracing: the ring buffer, the filter that fills it, and the endpoint that serves it. */
class RequestTraceTest {

    @BeforeEach
    @AfterEach
    void clear() {
        RequestTrace.clear();
    }

    @Test
    void recentReturnsNewestFirstAndTruncatesLongQueries() {
        StringBuilder longQuery = new StringBuilder();
        for (int i = 0; i < 300; i++) longQuery.append('a');

        RequestTrace.record("GET", "/api/panchang", "date=2031-01-15", 200, 12);
        RequestTrace.record("GET", "/api/chart", longQuery.toString(), 400, 3);
        RequestTrace.record("DELETE", "/api/cache", null, 200, 1);

        Map<String, Object> snap = RequestTrace.snapshot(10);
        assertEquals(3L, snap.get("totalRequests"));
        assertEquals(3, snap.get("recorded"));
        assertEquals(1L, snap.get("errorsInView"), "one 4xx response in view");

        @SuppressWarnings("unchecked")
        List<RequestTrace.Entry> entries = (List<RequestTrace.Entry>) snap.get("requests");
        assertEquals(3, entries.size());
        assertEquals("DELETE", entries.get(0).method(), "newest first");
        assertEquals(400, entries.get(1).status());
        assertTrue(entries.get(1).query().length() <= 201, "query is truncated to 200 chars + ellipsis: "
                + entries.get(1).query().length());
        assertNull(entries.get(0).query(), "no query on DELETE");
        assertEquals(12, entries.get(2).durationMillis());

        List<RequestTrace.Entry> limited = RequestTrace.recent(1);
        assertEquals(1, limited.size());
        assertEquals("DELETE", limited.get(0).method());
    }

    @Test
    void filterRecordsTheRequestWithStatusAndDuration() throws Exception {
        RequestTraceFilter filter = new RequestTraceFilter(true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/panchang");
        request.setQueryString("date=2031-01-15&latitude=13.63");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());

        List<RequestTrace.Entry> entries = RequestTrace.recent(5);
        assertEquals(1, entries.size());
        RequestTrace.Entry e = entries.get(0);
        assertEquals("GET", e.method());
        assertEquals("/api/panchang", e.path());
        assertEquals("date=2031-01-15&latitude=13.63", e.query());
        assertEquals(200, e.status());
        assertTrue(e.durationMillis() >= 0);
        assertTrue(e.timestampMillis() > 0);
    }

    @Test
    void filterRecordsErrorStatuses() throws Exception {
        RequestTraceFilter filter = new RequestTraceFilter(true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/compatibility");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(429);
        filter.doFilter(request, response, new MockFilterChain());

        assertEquals(429, RequestTrace.recent(1).get(0).status(), "rejected requests are traced too");
    }

    @Test
    void telemetryEndpointsAreNotRecordedInTheLog() throws Exception {
        RequestTraceFilter filter = new RequestTraceFilter(true);
        filter.doFilter(new MockHttpServletRequest("GET", "/api/cache/stats"),
                new MockHttpServletResponse(), new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("GET", "/api/cache/trace"),
                new MockHttpServletResponse(), new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("GET", "/api/trace/requests"),
                new MockHttpServletResponse(), new MockFilterChain());

        assertTrue(RequestTrace.recent(5).isEmpty(), "dashboard polling must not pollute the request log");
    }

    @Test
    void disabledFilterRecordsNothing() throws Exception {
        RequestTraceFilter filter = new RequestTraceFilter(false);
        filter.doFilter(new MockHttpServletRequest("GET", "/api/panchang"),
                new MockHttpServletResponse(), new MockFilterChain());
        assertTrue(RequestTrace.recent(5).isEmpty());
    }

    @Test
    void requestsEndpointServesTheLog() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TraceController()).build();
        RequestTrace.record("GET", "/api/chart", "birthTime=1990-05-15T14:30:00", 200, 41);

        mockMvc.perform(get("/api/trace/requests?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(1))
                .andExpect(jsonPath("$.recorded").value(1))
                .andExpect(jsonPath("$.requests[0].method").value("GET"))
                .andExpect(jsonPath("$.requests[0].path").value("/api/chart"))
                .andExpect(jsonPath("$.requests[0].status").value(200))
                .andExpect(jsonPath("$.requests[0].durationMillis").value(41));
    }

    @Test
    void adminDashboardAssetIsOnTheClasspathAndReferencesTheApis() throws Exception {
        try (java.io.InputStream in = getClass().getClassLoader()
                .getResourceAsStream("static/admin/index.html")) {
            assertNotNull(in, "static/admin/index.html must be packaged");
            String html = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(html.contains("/api/cache/stats"));
            assertTrue(html.contains("/api/cache/entries"));
            assertTrue(html.contains("/api/cache/trace"));
            assertTrue(html.contains("/api/trace/requests"));
            assertTrue(html.contains("Cached entries"));
            assertTrue(html.contains("Cache trace"));
            assertTrue(html.contains("Recent requests"));
        }
    }
}