package com.example.purnima;

import com.example.purnima.controller.AstrologyController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pins the REST contract of {@code GET /api/chart}: the optional {@code timezone} parameter is
 * honoured in the calculation and echoed in the response; an invalid zone is a 400, not a silent
 * fallback to UTC.
 */
class AstrologyControllerChartTest {

    private static final String BASE =
            "/api/chart?birthTime=1990-05-15T14:30:00&latitude=19.076&longitude=72.877&placeName=Mumbai";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AstrologyController(new PurnimaAstrology(true))).build();
    }

    @Test
    void timezoneParameterIsAppliedAndEchoed() throws Exception {
        mockMvc.perform(get(BASE + "&timezone=Asia/Kolkata"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthData.timeZone").value("Asia/Kolkata"))
                // 14:30 IST = 09:00 UTC: sidereal lagna is Leo, not the Scorpio the UTC misread gives
                .andExpect(jsonPath("$.houses[0].rashi").value("SINH"))
                .andExpect(jsonPath("$.planetaryPositions[0].nakshatra").exists())
                .andExpect(jsonPath("$.planetaryPositions[0].nakshatraPada").isNumber())
                .andExpect(jsonPath("$.planetaryPositions[0].nakshatraLord").exists());
    }

    @Test
    void chartWithoutTimezoneKeepsWorking() throws Exception {
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.houses[0].rashi").exists())
                .andExpect(jsonPath("$.birthData.timeZone").exists());
    }

    @Test
    void invalidTimezoneIsA400NotASilentFallback() throws Exception {
        mockMvc.perform(get(BASE + "&timezone=Not/AZone"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Invalid timezone")));
    }

    @Test
    void housesAreWholeSignOverRest() throws Exception {
        mockMvc.perform(get(BASE + "&timezone=Asia/Kolkata"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.houses.length()").value(12))
                .andExpect(jsonPath("$.houses[0].startDegree").value(120.0))  // Leo starts at 120°
                .andExpect(jsonPath("$.houses[1].rashi").value("KANYA"));
    }
}