package com.example.purnima;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import com.example.purnima.model.BirthData;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the PurnimaAstrology class.
 */
class AppTest {

    /**
     * Test the PurnimaAstrology constructor and basic functionality.
     */
    @Test
    void testPurnimaAstrologyCreation() {
        PurnimaAstrology astrology = new PurnimaAstrology();
        assertNotNull(astrology, "PurnimaAstrology should not be null");
    }

    /**
     * Test the createBirthData method.
     */
    @Test
    void testCreateBirthData() {
        LocalDateTime birthTime = LocalDateTime.of(1990, 5, 15, 14, 30);
        BirthData birthData = PurnimaAstrology.createBirthData(birthTime, 19.0760, 72.8777, "Mumbai");

        assertNotNull(birthData, "BirthData should not be null");
        assertEquals(birthTime, birthData.getBirthDateTime(), "Birth date should match");
        assertEquals(19.0760, birthData.getLatitude(), 0.001, "Latitude should match");
        assertEquals(72.8777, birthData.getLongitude(), 0.001, "Longitude should match");
        assertEquals("Mumbai", birthData.getPlaceName(), "Place name should match");
    }

    /**
     * Test the getVersion method.
     */
    @Test
    void testGetVersion() {
        String version = PurnimaAstrology.getVersion();
        assertNotNull(version, "Version should not be null");
        assertTrue(version.contains("Purnima"), "Version should contain 'Purnima'");
        assertTrue(version.contains("Swiss Ephemeris"), "Version should contain 'Swiss Ephemeris'");
    }
}
