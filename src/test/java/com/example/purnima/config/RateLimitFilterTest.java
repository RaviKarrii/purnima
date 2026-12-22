package com.example.purnima.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {

    private MockHttpServletResponse call(RateLimitFilter filter, String uri, String remoteAddr) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        request.setRemoteAddr(remoteAddr);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void allowsBurstThenRejectsWithRetryAfter() throws Exception {
        // 60 requests/minute refill (1 token/second) with a burst of 3.
        RateLimitFilter filter = new RateLimitFilter(true, 60, 3);
        for (int i = 0; i < 3; i++) {
            assertEquals(200, call(filter, "/api/panchang", "10.0.0.1").getStatus(),
                    "burst request " + i + " should pass");
        }
        MockHttpServletResponse limited = call(filter, "/api/panchang", "10.0.0.1");
        assertEquals(429, limited.getStatus());
        assertEquals("60", limited.getHeader("X-RateLimit-Limit"), "limit header reflects requests/minute");
        String retryAfter = limited.getHeader("Retry-After");
        assertNotNull(retryAfter);
        assertTrue(Integer.parseInt(retryAfter) >= 1, "Retry-After should be a positive number of seconds");
    }

    @Test
    void tracksClientsIndependently() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 60, 1);
        assertEquals(200, call(filter, "/api/panchang", "10.0.0.1").getStatus());
        assertEquals(429, call(filter, "/api/panchang", "10.0.0.1").getStatus());
        assertEquals(200, call(filter, "/api/panchang", "10.0.0.2").getStatus(),
                "a different client keeps its own bucket");
    }

    @Test
    void usesForwardedForHeaderFromProxies() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 60, 1);

        MockHttpServletRequest first = new MockHttpServletRequest("GET", "/api/panchang");
        first.setRequestURI("/api/panchang");
        first.setRemoteAddr("10.0.0.9"); // same proxy address for both calls
        first.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.9");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(first, firstResponse, new MockFilterChain());
        assertEquals(200, firstResponse.getStatus());

        MockHttpServletRequest second = new MockHttpServletRequest("GET", "/api/panchang");
        second.setRequestURI("/api/panchang");
        second.setRemoteAddr("10.0.0.9");
        second.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.9");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(second, secondResponse, new MockFilterChain());
        assertEquals(429, secondResponse.getStatus(), "same forwarded client shares one bucket");
    }

    @Test
    void doesNotLimitNonApiPaths() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 60, 1);
        for (int i = 0; i < 5; i++) {
            assertEquals(200, call(filter, "/actuator/health", "10.0.0.3").getStatus());
        }
    }

    @Test
    void disabledLimitLetsEverythingThrough() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(false, 60, 1);
        for (int i = 0; i < 10; i++) {
            assertEquals(200, call(filter, "/api/panchang", "10.0.0.4").getStatus());
        }
    }

    @Test
    void keepsBucketsThatHaveRecentTraffic() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 60, 1);
        call(filter, "/api/panchang", "10.0.0.5");
        assertEquals(1, filter.trackedClients());
        filter.evictIdleBuckets();
        // One token was consumed, so the bucket is not full and must survive eviction.
        assertEquals(1, filter.trackedClients());
    }
}
