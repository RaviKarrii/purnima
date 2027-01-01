package com.example.purnima;

import com.example.purnima.cache.CalcCaches;
import com.example.purnima.controller.CacheController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pins the cache diagnostics endpoints. */
class CacheControllerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        CalcCaches.clear();
        mockMvc = MockMvcBuilders.standaloneSetup(new CacheController()).build();
    }

    @Test
    void statsReportConfigAndCounters() throws Exception {
        mockMvc.perform(get("/api/cache/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.ttlSeconds").value(21600))
                .andExpect(jsonPath("$.gridDegrees").value(0.1))
                .andExpect(jsonPath("$.panchang.hits").isNumber())
                .andExpect(jsonPath("$.panchang.misses").isNumber())
                .andExpect(jsonPath("$.muhurta.entries").isNumber());
    }

    @Test
    void deleteClearsBothCaches() throws Exception {
        mockMvc.perform(delete("/api/cache"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.panchang.entries").value(0))
                .andExpect(jsonPath("$.muhurta.entries").value(0))
                .andExpect(jsonPath("$.panchang.hits").value(0));
    }
}