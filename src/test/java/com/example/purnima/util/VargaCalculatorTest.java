package com.example.purnima.util;

import com.example.purnima.api.ChartGenerator.VargaType;
import com.example.purnima.model.Rashi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the divisional-chart (varga) sign mapping — pure arithmetic on the rashi and the degree
 * within it, per Brihat Parashara Hora Shastra.
 */
class VargaCalculatorTest {

    private static int sign(Rashi rashi, double degree, VargaType type) {
        return VargaCalculator.vargaSignIndex(rashi, degree, type);
    }

    @Test
    void navamsaFollowsMovableFixedDualStartingPoints() {
        // D-9: movable signs start from Aries, fixed from Capricorn, dual from Cancer.
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 0.0, VargaType.NAVAMSA));        // Aries -> Aries
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 3.32, VargaType.NAVAMSA));       // 1st pada
        assertEquals(Rashi.VRISHABH.ordinal(), sign(Rashi.MESH, 3.34, VargaType.NAVAMSA));   // 2nd pada
        assertEquals(Rashi.MAKAR.ordinal(), sign(Rashi.VRISHABH, 0.0, VargaType.NAVAMSA));   // Taurus -> Capricorn
        assertEquals(Rashi.TULA.ordinal(), sign(Rashi.MITHUN, 0.0, VargaType.NAVAMSA));     // Gemini (dual) -> 5th = Libra
        // Moon 5.5° Capricorn: Capricorn is movable, so its navamsas start from Capricorn itself —
        // 0-3°20' Capricorn, 3°20'-6°40' Aquarius, and the 9th (29°…) Virgo.
        assertEquals(Rashi.MAKAR.ordinal(), sign(Rashi.MAKAR, 1.0, VargaType.NAVAMSA));
        assertEquals(Rashi.KUMBH.ordinal(), sign(Rashi.MAKAR, 5.5, VargaType.NAVAMSA));
        assertEquals(Rashi.KANYA.ordinal(), sign(Rashi.MAKAR, 29.99, VargaType.NAVAMSA));
    }

    @Test
    void horaIsSunAndMoonSignsOnly() {
        // D-2: odd signs first half Leo, second half Cancer; even signs the reverse.
        assertEquals(Rashi.SINH.ordinal(), sign(Rashi.MESH, 5.0, VargaType.HORA));
        assertEquals(Rashi.KARK.ordinal(), sign(Rashi.MESH, 20.0, VargaType.HORA));
        assertEquals(Rashi.KARK.ordinal(), sign(Rashi.VRISHABH, 5.0, VargaType.HORA));
        assertEquals(Rashi.SINH.ordinal(), sign(Rashi.VRISHABH, 20.0, VargaType.HORA));
    }

    @Test
    void drekkanaCountsSameFifthNinth() {
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 0.0, VargaType.DREKKANA));
        assertEquals(Rashi.SINH.ordinal(), sign(Rashi.MESH, 10.0, VargaType.DREKKANA));   // 5th from Aries
        assertEquals(Rashi.DHANU.ordinal(), sign(Rashi.MESH, 25.0, VargaType.DREKKANA));  // 9th from Aries
    }

    @Test
    void saptamsaAndDashamsaOffsetsForEvenSigns() {
        // D-7: odd from the rashi, even from the 7th.
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 1.0, VargaType.SAPTAMSA));
        assertEquals(Rashi.VRISHCHIK.ordinal(), sign(Rashi.VRISHABH, 1.0, VargaType.SAPTAMSA)); // 7th from Taurus = Scorpio
        // D-10: odd from the rashi, even from the 9th.
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 1.0, VargaType.DASHAMSA));
        assertEquals(Rashi.MAKAR.ordinal(), sign(Rashi.VRISHABH, 1.0, VargaType.DASHAMSA)); // 9th from Taurus
    }

    @Test
    void trimsamsaUsesClassicalDegreesAndLords() {
        // Odd sign (Aries): 5° Mars/Aries, 5° Saturn/Aquarius, 8° Mercury/Gemini, 7° Jupiter/Sagittarius, 5° Venus/Libra.
        assertEquals(Rashi.MESH.ordinal(), sign(Rashi.MESH, 4.9, VargaType.TRIMSAMSA));
        assertEquals(Rashi.KUMBH.ordinal(), sign(Rashi.MESH, 5.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.MITHUN.ordinal(), sign(Rashi.MESH, 10.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.DHANU.ordinal(), sign(Rashi.MESH, 18.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.TULA.ordinal(), sign(Rashi.MESH, 25.0, VargaType.TRIMSAMSA));
        // Even sign (Taurus): reversed order — Venus/Taurus, Mercury/Virgo, Jupiter/Pisces, Saturn/Capricorn, Mars/Scorpio.
        assertEquals(Rashi.VRISHABH.ordinal(), sign(Rashi.VRISHABH, 1.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.KANYA.ordinal(), sign(Rashi.VRISHABH, 5.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.MEEN.ordinal(), sign(Rashi.VRISHABH, 12.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.MAKAR.ordinal(), sign(Rashi.VRISHABH, 20.0, VargaType.TRIMSAMSA));
        assertEquals(Rashi.VRISHCHIK.ordinal(), sign(Rashi.VRISHABH, 25.0, VargaType.TRIMSAMSA));
    }

    @Test
    void boundaryDegreesClampToLastDivision() {
        for (VargaType type : VargaType.values()) {
            int s = sign(Rashi.MEEN, 29.99999, type);
            assertEquals(true, s >= 0 && s < 12, type + " returned out-of-range sign " + s);
            int sLow = sign(Rashi.MEEN, 0.0, type);
            assertEquals(true, sLow >= 0 && sLow < 12, type + " returned out-of-range sign " + sLow);
        }
    }
}