package com.example.purnima.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiKeyFilterTest {

    private MockHttpServletResponse call(ApiKeyFilter filter, String uri, String headerName, String headerValue)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        if (headerName != null && headerValue != null) {
            request.addHeader(headerName, headerValue);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void openApiStaysOpenWhenNoKeyConfigured() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("", "X-API-Key");
        assertEquals(200, call(filter, "/api/panchang", null, null).getStatus());
    }

    @Test
    void rejectsRequestWithoutKey() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-API-Key");
        MockHttpServletResponse response = call(filter, "/api/panchang", null, null);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/json"),
                "error body should be JSON, was " + response.getContentType());
        assertEquals("{\"status\":401,\"error\":\"Unauthorized\",\"message\":"
                + "\"Missing or invalid API key. Send it in the X-API-Key header.\"}", response.getContentAsString());
    }

    @Test
    void rejectsWrongKey() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-API-Key");
        assertEquals(401, call(filter, "/api/panchang", "X-API-Key", "nope").getStatus());
    }

    @Test
    void acceptsConfiguredHeader() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-API-Key");
        assertEquals(200, call(filter, "/api/panchang", "X-API-Key", "s3cret").getStatus());
    }

    @Test
    void acceptsCustomHeaderName() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-Purnima-Token");
        assertEquals(200, call(filter, "/api/panchang", "X-Purnima-Token", "s3cret").getStatus());
    }

    @Test
    void acceptsBearerToken() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-API-Key");
        assertEquals(200, call(filter, "/api/panchang", "Authorization", "Bearer s3cret").getStatus());
    }

    @Test
    void healthEndpointsAreNeverGated() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("s3cret", "X-API-Key");
        MockHttpServletResponse response = call(filter, "/actuator/health/readiness", null, null);
        assertEquals(200, response.getStatus());
        assertNull(response.getHeader("WWW-Authenticate"));
    }
}
