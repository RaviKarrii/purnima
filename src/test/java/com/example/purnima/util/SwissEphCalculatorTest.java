package com.example.purnima.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import com.example.purnima.util.SwissEphCalculator.LunarPhase;
import com.example.purnima.util.SwissEphCalculator.NakshatraInfo;
import com.example.purnima.util.SwissEphCalculator.PlanetaryPosition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwissEphCalculatorTest {

    @Test
    void testCalculatePlanetPosition() {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 1, 12, 0);
        double latitude = 19.0760;
        double longitude = 72.8777;

        PlanetaryPosition sunPos = SwissEphCalculator.calculatePlanetPosition(dateTime, latitude, longitude, "Sun");
        assertNotNull(sunPos);
        assertEquals("Sun", sunPos.getPlanetName());
        assertTrue(sunPos.getLongitude() >= 0 && sunPos.getLongitude() < 360);

        PlanetaryPosition moonPos = SwissEphCalculator.calculatePlanetPosition(dateTime, latitude, longitude, "Moon");
        assertNotNull(moonPos);
        assertEquals("Moon", moonPos.getPlanetName());
        assertTrue(moonPos.getLongitude() >= 0 && moonPos.getLongitude() < 360);
    }

    @Test
    void testCalculateAscendant() {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 1, 12, 0);
        double latitude = 19.0760;
        double longitude = 72.8777;

        double ascendant = SwissEphCalculator.calculateAscendant(dateTime, latitude, longitude);
        assertTrue(ascendant >= 0 && ascendant < 360, "Ascendant should be between 0 and 360");
    }

    @Test
    void testCalculateHouseCusps() {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 1, 12, 0);
        double latitude = 19.0760;
        double longitude = 72.8777;

        double[] cusps = SwissEphCalculator.calculateHouseCusps(dateTime, latitude, longitude);
        assertNotNull(cusps);
        assertEquals(12, cusps.length);
        for (double cusp : cusps) {
            assertTrue(cusp >= 0 && cusp < 360, "House cusp should be between 0 and 360");
        }
    }

    @Test
    void testCalculateLunarPhase() {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 1, 12, 0);
        double latitude = 19.0760;
        double longitude = 72.8777;

        LunarPhase phase = SwissEphCalculator.calculateLunarPhase(dateTime, latitude, longitude);
        assertNotNull(phase);
        assertTrue(phase.getTithi() >= 1 && phase.getTithi() <= 30, "Tithi should be between 1 and 30");
    }

    @Test
    void testCalculateNakshatra() {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 1, 12, 0);
        double latitude = 19.0760;
        double longitude = 72.8777;

        NakshatraInfo nakshatra = SwissEphCalculator.calculateNakshatra(dateTime, latitude, longitude);
        assertNotNull(nakshatra);
        assertTrue(nakshatra.getNakshatraNumber() >= 1 && nakshatra.getNakshatraNumber() <= 27,
                "Nakshatra number should be between 1 and 27");
    }

    @Test
    void ephemerisPathIsResolvedOrDefaulted() {
        // No .se1 files exist in CI, so the calculator must start in Moshier mode instead of
        // pointing at a hard-coded developer path.
        assertNotNull(SwissEphCalculator.getEphemerisPath());
    }

    @Test
    void lahirAyanamsaMatchesReference() {
        // Regression guard: if swe_set_ephe_path is ever skipped when no data directory is
        // configured, the Lahiri ayanamsa silently shifts by ~0.88 degrees (25.12 instead of
        // 24.23 for 2026), which moves tithi/nakshatra/yoga boundaries by up to an hour.
        double ayanamsa = SwissEphCalculator.getAyanamsa(LocalDateTime.of(2026, 1, 1, 0, 0));
        assertEquals(24.23, ayanamsa, 0.15,
                "Lahiri ayanamsa for 2026 must stay near 24.23 degrees, was " + ayanamsa);
    }
}
