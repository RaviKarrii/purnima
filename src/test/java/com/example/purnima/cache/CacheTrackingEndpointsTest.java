package com.example.purnima.cache;

import com.example.purnima.controller.CacheController;
import com.example.purnima.service.DefaultMuhurtaCalculator;
import com.example.purnima.service.DefaultPanchangCalculator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tracking/tracing views over the two calculation caches, through CalcCaches and the REST layer. */
class CacheTrackingEndpointsTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final double LAT = 13.63;
    private static final double LON = 79.42;
    private static final LocalDate DAY = LocalDate.of(2031, 3, 2);

    private DefaultPanchangCalculator panchang;
    private DefaultMuhurtaCalculator muhurta;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        CalcCaches.clear();
        RequestTrace.clear();
        LocaleContextHolder.setLocale(Locale.US);
        ReloadableResourceBundleMessageSource messages = new ReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:messages");
        messages.setDefaultEncoding("UTF-8");
        panchang = new DefaultPanchangCalculator(messages);
        muhurta = new DefaultMuhurtaCalculator(messages);
        mockMvc = MockMvcBuilders.standaloneSetup(new CacheController()).build();
    }

    @AfterEach
    void tearDown() {
        CalcCaches.clear();
        RequestTrace.clear();
        LocaleContextHolder.setLocale(Locale.US);
    }

    @Test
    void entriesExposeCachedKeysWithMetadata() {
        panchang.calculatePanchang(DAY.atStartOfDay(), LAT, LON, "Tirupati", IST);
        panchang.calculatePanchang(DAY.atStartOfDay(), LAT, LON, "Tirupati", IST);

        Map<String, Object> entries = CalcCaches.entries();
        @SuppressWarnings("unchecked")
        List<TtlCache.EntryInfo<String>> panchangEntries = (List<TtlCache.EntryInfo<String>>) entries.get("panchang");
        assertEquals(1, panchangEntries.size());
        TtlCache.EntryInfo<String> info = panchangEntries.get(0);
        assertTrue(info.key().startsWith("panchang|2031-03-02|13.6|79.4|Asia/Kolkata|"),
                "key carries date, snapped coordinates, zone and locale: " + info.key());
        assertEquals(1, info.hits(), "second request was a cache hit");
        assertTrue(info.expiresAtMillis() > info.createdAtMillis());
    }

    @Test
    void traceMergesBothCachesNewestFirstAndRespectsLimit() {
        panchang.calculatePanchang(DAY.atStartOfDay(), LAT, LON, "Tirupati", IST);
        muhurta.calculateMuhurta(DAY, LAT, LON, IST);

        List<Map<String, Object>> trace = CalcCaches.trace(100);
        assertTrue(trace.size() >= 4, "miss+compute for both caches: " + trace.size());
        assertTrue(trace.stream().anyMatch(e -> "panchang".equals(e.get("cache"))));
        assertTrue(trace.stream().anyMatch(e -> "muhurta".equals(e.get("cache"))));
        assertTrue(trace.stream().anyMatch(e -> "COMPUTE".equals(e.get("op"))
                && ((Long) e.get("durationNanos")) > 0), "compute events carry a duration");
        for (int i = 1; i < trace.size(); i++) {
            assertTrue(((Long) trace.get(i - 1).get("timestampMillis")) >= ((Long) trace.get(i).get("timestampMillis")),
                    "events must be newest first");
        }

        List<Map<String, Object>> limited = CalcCaches.trace(2);
        assertEquals(2, limited.size(), "limit caps the merged trace");
    }

    @Test
    void statsReportTraceSizeAndServerClock() {
        Map<String, Object> stats = CalcCaches.stats();
        assertEquals(200, stats.get("traceSize"));
        assertNotNull(stats.get("serverMillis"));
        assertTrue((Long) stats.get("serverMillis") > 0);
    }

    @Test
    void entriesEndpointReturnsArraysForBothCaches() throws Exception {
        panchang.calculatePanchang(DAY.atStartOfDay(), LAT, LON, "Tirupati", IST);
        mockMvc.perform(get("/api/cache/entries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.panchang").isArray())
                .andExpect(jsonPath("$.panchang[0].key").exists())
                .andExpect(jsonPath("$.panchang[0].hits").isNumber())
                .andExpect(jsonPath("$.panchang[0].createdAtMillis").isNumber())
                .andExpect(jsonPath("$.muhurta").isArray());
    }

    @Test
    void traceEndpointReturnsRecentEvents() throws Exception {
        panchang.calculatePanchang(DAY.atStartOfDay(), LAT, LON, "Tirupati", IST);
        mockMvc.perform(get("/api/cache/trace?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].cache").value("panchang"))
                .andExpect(jsonPath("$[0].op").exists())
                .andExpect(jsonPath("$[0].timestampMillis").isNumber());
    }
}