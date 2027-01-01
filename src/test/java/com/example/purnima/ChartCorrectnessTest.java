package com.example.purnima;

import com.example.purnima.api.ChartGenerator;
import com.example.purnima.api.ChartGenerator.DashaType;
import com.example.purnima.api.ChartGenerator.PeriodType;
import com.example.purnima.api.ChartGenerator.VargaType;
import com.example.purnima.model.BirthData;
import com.example.purnima.model.ChartResult;
import com.example.purnima.model.Planet;
import com.example.purnima.model.Rashi;
import com.example.purnima.service.AccurateChartGenerator;
import com.example.purnima.util.VargaCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Correctness of the chart pipeline: timezone handling, whole-sign houses, nakshatra/pada on every
 * planet, divisional charts (pure longitude projection), transit charts against natal houses, and
 * the removal of the fake compatibility-chart stub.
 *
 * <p>Reference moment: 15 May 1990, 14:30 IST in Mumbai = 09:00 UTC = JD 2448026.875.
 * Sidereal lagna is Leo (≈147.4°); the Moon is in Capricorn (≈2.5°) in Uttara Ashadha.
 */
class ChartCorrectnessTest {

    private static final double MUMBAI_LAT = 19.076;
    private static final double MUMBAI_LON = 72.877;
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final PurnimaAstrology astrology = new PurnimaAstrology(true);

    private BirthData mumbaiIst() {
        return new BirthData(LocalDateTime.of(1990, 5, 15, 14, 30), MUMBAI_LAT, MUMBAI_LON, "Mumbai", IST);
    }

    private BirthData mumbaiUtc(LocalDateTime utc) {
        return new BirthData(utc, MUMBAI_LAT, MUMBAI_LON, "Mumbai", ZoneOffset.UTC);
    }

    // ---------------------------------------------------------------- timezone

    @Test
    void birthTimeIsInterpretedInItsOwnTimezone() {
        ChartResult ist = astrology.generateBirthChart(mumbaiIst());
        ChartResult utc = astrology.generateBirthChart(mumbaiUtc(LocalDateTime.of(1990, 5, 15, 9, 0)));

        assertEquals(utc.getAscendant().getRashi(), ist.getAscendant().getRashi(),
                "14:30 Asia/Kolkata must equal 09:00 UTC");
        assertEquals(utc.getAscendant().getStartDegree(), ist.getAscendant().getStartDegree(), 1e-9);
        for (Planet planet : Planet.values()) {
            ChartResult.PlanetaryPosition a = ist.getPlanetaryPosition(planet);
            ChartResult.PlanetaryPosition b = utc.getPlanetaryPosition(planet);
            assertEquals(b.getRashi(), a.getRashi(), planet + " rashi");
            assertEquals(b.getDegreeInRashi(), a.getDegreeInRashi(), 1e-9, planet + " degree");
            assertEquals(b.getHouseNumber(), a.getHouseNumber(), planet + " house");
        }
    }

    @Test
    void treatingLocalTimeAsUtcRotatesTheLagna() {
        // The old bug: 14:30 IST computed as 14:30 UTC puts the lagna in Scorpio instead of Leo.
        ChartResult correct = astrology.generateBirthChart(mumbaiIst());
        ChartResult buggy = astrology.generateBirthChart(mumbaiUtc(LocalDateTime.of(1990, 5, 15, 14, 30)));

        assertEquals(Rashi.SINH, correct.getAscendant().getRashi());
        assertEquals(Rashi.VRISHCHIK, buggy.getAscendant().getRashi());
        assertNotEquals(correct.getAscendant().getRashi(), buggy.getAscendant().getRashi());
    }

    // ------------------------------------------------------------ whole-sign houses

    @Test
    void housesAreWholeSignAndContainOnlyTheirOwnSign() {
        ChartResult chart = astrology.generateBirthChart(mumbaiIst());
        Rashi lagna = chart.getAscendant().getRashi();

        for (int h = 1; h <= 12; h++) {
            ChartResult.House house = chart.getHouse(h);
            Rashi expected = Rashi.values()[(lagna.ordinal() + h - 1) % 12];
            assertEquals(h, house.getHouseNumber());
            assertEquals(expected, house.getRashi(), "house " + h + " rashi");
            assertEquals(expected.getStartDegree(), house.getStartDegree(), 1e-9,
                    "house " + h + " must start on its sign boundary, not a quadrant cusp");
            assertEquals(expected.getEndDegree(), house.getEndDegree(), 1e-9);
            for (ChartResult.PlanetaryPosition p : house.getPlanets()) {
                assertEquals(expected, p.getRashi(),
                        p.getPlanet() + " sits in house " + h + " but in " + p.getRashi());
            }
        }

        for (ChartResult.PlanetaryPosition p : chart.getPlanetaryPositions()) {
            int expectedHouse = ((p.getRashi().ordinal() - lagna.ordinal() + 12) % 12) + 1;
            assertEquals(expectedHouse, p.getHouseNumber(), p.getPlanet() + " house number");
            assertTrue(contains(chart.getHouse(expectedHouse).getPlanets(), p),
                    p.getPlanet() + " must appear in its house");
        }
    }

    @Test
    void moongInCapricornWithLeoLagnaIsSixthHouse() {
        ChartResult chart = astrology.generateBirthChart(mumbaiIst());
        ChartResult.PlanetaryPosition moon = chart.getPlanetaryPosition(Planet.MOON);
        assertEquals(Rashi.MAKAR, moon.getRashi());
        // Leo lagna: Leo(H1) Virgo(2) Libra(3) Scorpio(4) Sagittarius(5) Capricorn(6)
        assertEquals(6, moon.getHouseNumber());
    }

    // --------------------------------------------------------- nakshatra / pada

    @Test
    void everyPlanetCarriesNakshatraPadaAndLord() {
        ChartResult chart = astrology.generateBirthChart(mumbaiIst());
        for (ChartResult.PlanetaryPosition p : chart.getPlanetaryPositions()) {
            assertNotNull(p.getNakshatra(), p.getPlanet() + " nakshatra");
            assertTrue(p.getNakshatraPada() >= 1 && p.getNakshatraPada() <= 4,
                    p.getPlanet() + " pada out of range: " + p.getNakshatraPada());
            assertNotNull(p.getNakshatraLord(), p.getPlanet() + " nakshatra lord");
        }
    }

    @Test
    void moonNakshatraIsTheJanmaNakshatraForTheBirth() {
        ChartResult chart = astrology.generateBirthChart(mumbaiIst());
        ChartResult.PlanetaryPosition moon = chart.getPlanetaryPosition(Planet.MOON);
        // Moon ≈ 271.7° sidereal (Capricorn 1.73°) -> nakshatra 21 (Uttara Ashadha), pada 2, lord Sun
        assertEquals("Uttara Ashadha", moon.getNakshatra());
        assertEquals(2, moon.getNakshatraPada());
        assertEquals("Sun", moon.getNakshatraLord());
    }

    // ------------------------------------------------------------- divisional chart

    @Test
    void navamsaKeepsDegreesAndProjectsSignsInsteadOfShiftingTime() {
        BirthData birth = mumbaiUtc(LocalDateTime.of(1990, 5, 15, 14, 30));
        ChartResult rashi = astrology.generateBirthChart(birth);
        ChartResult navamsa = astrology.generateDivisionalChart(birth, VargaType.NAVAMSA);

        for (Planet planet : Planet.values()) {
            ChartResult.PlanetaryPosition d1 = rashi.getPlanetaryPosition(planet);
            ChartResult.PlanetaryPosition d9 = navamsa.getPlanetaryPosition(planet);
            assertEquals(d1.getDegreeInRashi(), d9.getDegreeInRashi(), 1e-9,
                    planet + " degree must be unchanged in a divisional chart");
            int expectedSign = VargaCalculator.vargaSignIndex(d1.getRashi(), d1.getDegreeInRashi(), VargaType.NAVAMSA);
            assertEquals(expectedSign, d9.getRashi().ordinal(), planet + " navamsa sign");
            assertEquals(d1.getNakshatra(), d9.getNakshatra(), planet + " nakshatra comes from the rashi longitude");
        }

        // The old stub added 9 hours to the birth time and returned a chart of a different moment.
        ChartResult timeShifted = astrology.generateBirthChart(
                mumbaiUtc(LocalDateTime.of(1990, 5, 15, 23, 30)));
        assertNotEquals(timeShifted.getPlanetaryPosition(Planet.MOON).getDegreeInRashi(),
                navamsa.getPlanetaryPosition(Planet.MOON).getDegreeInRashi(),
                "a divisional chart must not be the chart of a shifted moment");
    }

    @Test
    void navamsaLagnaIsProjectedFromTheRashiLagna() {
        LocalDateTime utc = LocalDateTime.of(1990, 5, 15, 14, 30);
        BirthData birth = mumbaiUtc(utc);
        ChartResult rashi = astrology.generateBirthChart(birth);
        ChartResult navamsa = astrology.generateDivisionalChart(birth, VargaType.NAVAMSA);

        double lagna = com.example.purnima.util.SwissEphCalculator.calculateAscendant(utc, MUMBAI_LAT, MUMBAI_LON);
        assertEquals(rashi.getAscendant().getRashi(), Rashi.getRashiForDegree(lagna));
        int expected = VargaCalculator.vargaSignIndex(
                Rashi.getRashiForDegree(lagna), lagna % 30.0, VargaType.NAVAMSA);
        assertEquals(expected, navamsa.getAscendant().getRashi().ordinal());
        assertEquals(navamsa.getAscendant().getRashi(), navamsa.getHouse(1).getRashi());
    }

    // ------------------------------------------------------------------ transit

    @Test
    void transitChartPlacesTransitPlanetsInNatalHouses() {
        BirthData natal = mumbaiUtc(LocalDateTime.of(1990, 5, 15, 14, 30));
        ChartResult natalChart = astrology.generateBirthChart(natal);
        LocalDateTime transitAt = LocalDateTime.of(2025, 1, 10, 12, 0);
        ChartResult transit = astrology.generateTransitChart(natal, transitAt);

        ChartResult.PlanetaryPosition sun = transit.getPlanetaryPosition(Planet.SUN);
        assertEquals(Rashi.DHANU, sun.getRashi(), "Sun is in Sagittarius on 10 Jan 2025 (sidereal)");

        Rashi natalLagna = natalChart.getAscendant().getRashi();
        assertEquals(natalLagna, transit.getAscendant().getRashi(), "houses stay anchored on the natal lagna");
        assertEquals(((sun.getRashi().ordinal() - natalLagna.ordinal() + 12) % 12) + 1, sun.getHouseNumber(),
                "transit planet house must be counted from the natal lagna");

        ChartResult.PlanetaryPosition natalSun = natalChart.getPlanetaryPosition(Planet.SUN);
        assertNotEquals(natalSun.getDegreeInRashi(), sun.getDegreeInRashi(), "transit moment must be honoured");
    }

    @Test
    void horoscopeChartIsTheTransitChartAtPeriodStart() {
        BirthData natal = mumbaiUtc(LocalDateTime.of(1990, 5, 15, 14, 30));
        LocalDateTime start = LocalDateTime.of(2025, 2, 1, 0, 0);
        ChartResult horoscope = astrology.generateHoroscopeChart(natal, PeriodType.MONTHLY, start);
        ChartResult transit = astrology.generateTransitChart(natal, start);

        assertEquals(transit.getAscendant().getRashi(), horoscope.getAscendant().getRashi());
        for (Planet p : Planet.values()) {
            ChartResult.PlanetaryPosition a = horoscope.getPlanetaryPosition(p);
            ChartResult.PlanetaryPosition b = transit.getPlanetaryPosition(p);
            assertEquals(b.getRashi(), a.getRashi(), p + " rashi");
            assertEquals(b.getDegreeInRashi(), a.getDegreeInRashi(), 1e-9, p + " degree");
            assertEquals(b.getHouseNumber(), a.getHouseNumber(), p + " house");
        }
    }

    // ------------------------------------------------------------ removed stubs

    @Test
    void compatibilityChartIsRejectedInsteadOfFakingAChart() {
        BirthData male = mumbaiUtc(LocalDateTime.of(1990, 5, 15, 14, 30));
        BirthData female = mumbaiUtc(LocalDateTime.of(1992, 8, 3, 6, 15));
        UnsupportedOperationException e = assertThrows(UnsupportedOperationException.class,
                () -> astrology.generateCompatibilityChart(male, female));
        assertTrue(e.getMessage().contains("Asthakoot"), "the error should point at the real API: " + e.getMessage());
    }

    @Test
    void dashaChartStartsFromTheMoonNakshatraAtBirth() {
        ReloadableResourceBundleMessageSource messages = new ReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:messages");
        messages.setDefaultEncoding("UTF-8");
        AccurateChartGenerator generator = new AccurateChartGenerator(messages);

        BirthData ist = mumbaiIst();
        ChartResult chart = astrology.generateBirthChart(ist);
        String moonLord = chart.getPlanetaryPosition(Planet.MOON).getNakshatraLord();

        ChartGenerator.DashaResult dasha = generator.generateDashaChart(ist, DashaType.VIMSHOTTARI);
        assertTrue(dasha.getDashaPeriods().length > 0, "dasha periods expected");
        assertEquals(moonLord, dasha.getDashaPeriods()[0].getPlanet(),
                "the first mahadasha belongs to the lord of the Moon's nakshatra");
        assertEquals(ist.getBirthDateTime(), dasha.getDashaPeriods()[0].getStartDate());
    }

    private static boolean contains(ChartResult.PlanetaryPosition[] planets, ChartResult.PlanetaryPosition target) {
        for (ChartResult.PlanetaryPosition p : planets) {
            if (p.getPlanet() == target.getPlanet()) return true;
        }
        return false;
    }
}