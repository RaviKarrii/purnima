package com.example.purnima.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pins the 27-nakshatra / 4-pada grid and the Vimshottari lord sequence. */
class NakshatraTest {

    @Test
    void zeroDegreesIsAshwiniPadaOne() {
        Nakshatra.Info info = Nakshatra.of(0.0);
        assertEquals(1, info.number());
        assertEquals("Ashwini", info.name());
        assertEquals(1, info.pada());
        assertEquals("Ketu", info.lord());
    }

    @Test
    void padaBoundariesAreThirteenDegreesTwentyMinutesOverFour() {
        assertEquals(1, Nakshatra.of(3.32).pada());
        assertEquals(2, Nakshatra.of(3.34).pada());
        assertEquals(4, Nakshatra.of(13.32).pada());
        assertEquals(2, Nakshatra.of(13.34).number()); // Bharani starts at 13°20'
    }

    @Test
    void lordsRepeatEveryNine() {
        assertEquals("Ketu", Nakshatra.of(0).lord());        // 1 Ashwini
        assertEquals("Venus", Nakshatra.of(20).lord());      // 2 Bharani
        assertEquals("Sun", Nakshatra.of(30).lord());        // 3 Krittika
        assertEquals("Moon", Nakshatra.of(45).lord());       // 4 Rohini
        assertEquals("Ketu", Nakshatra.of(13.3333 * 9 + 1).lord()); // 10 Magha
        assertEquals("Mercury", Nakshatra.of(359.5).lord()); // 27 Revati
    }

    @Test
    void moonAt13CapricornFallsInUttaraAshadha() {
        // 275.5° sidereal = 20*13°20' + 8.83° -> nakshatra 21 Uttara Ashadha, pada 3, lord Sun.
        Nakshatra.Info info = Nakshatra.of(275.5);
        assertEquals(21, info.number());
        assertEquals("Uttara Ashadha", info.name());
        assertEquals(3, info.pada());
        assertEquals("Sun", info.lord());
    }

    @Test
    void normalisesNegativeAndOutOfRangeLongitudes() {
        assertEquals(Nakshatra.of(10.0).number(), Nakshatra.of(370.0).number());
        assertEquals(Nakshatra.of(350.0).number(), Nakshatra.of(-10.0).number());
    }
}