package com.example.purnima.cache;

import com.example.purnima.model.MuhurtaResult;
import com.example.purnima.model.PanchangResult;
import com.example.purnima.service.DefaultMuhurtaCalculator;
import com.example.purnima.service.DefaultPanchangCalculator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the panchang and muhurta caches at the calculator layer: one computation per city-day,
 * shared across nearby coordinates, re-labelled with the caller's own place name.
 */
class CalculationCacheTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final double TIRUPATI_LAT = 13.63;
    private static final double TIRUPATI_LON = 79.42;
    private static final LocalDate DAY = LocalDate.of(2031, 1, 15);

    private DefaultPanchangCalculator panchang;
    private DefaultMuhurtaCalculator muhurta;

    @BeforeEach
    void setUp() {
        CalcCaches.clear();
        LocaleContextHolder.setLocale(Locale.US);
        ReloadableResourceBundleMessageSource messages = new ReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:messages");
        messages.setDefaultEncoding("UTF-8");
        panchang = new DefaultPanchangCalculator(messages);
        muhurta = new DefaultMuhurtaCalculator(messages);
    }

    @AfterEach
    void tearDown() {
        CalcCaches.clear();
        LocaleContextHolder.setLocale(Locale.US);
    }

    private static TtlCache.Stats panchangStats() {
        @SuppressWarnings("unchecked")
        TtlCache.Stats s = (TtlCache.Stats) CalcCaches.stats().get("panchang");
        return s;
    }

    // ----------------------------------------------------------------- panchang

    @Test
    void panchangIsComputedOncePerCityDay() {
        TtlCache.Stats before = panchangStats();
        PanchangResult first = panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        TtlCache.Stats afterFirst = panchangStats();
        PanchangResult second = panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        TtlCache.Stats afterSecond = panchangStats();

        assertEquals(before.misses() + 1, afterFirst.misses(), "first call computes");
        assertEquals(afterFirst.misses(), afterSecond.misses(), "second call must not recompute");
        assertEquals(afterFirst.hits() + 1, afterSecond.hits(), "second call is a cache hit");

        assertEquals(first.getVara().getVaraNumber(), second.getVara().getVaraNumber());
        assertEquals(first.getTithi().size(), second.getTithi().size());
        assertEquals(first.getSunrise(), second.getSunrise());
    }

    @Test
    void nearbyCoordinatesShareOneEntryButTheEchoedPlaceNameIsTheCallers() {
        long missesBefore = panchangStats().misses();
        panchang.calculatePanchang(DAY.atStartOfDay(), 13.63, 79.42, "Tirupati", IST);
        long missesAfterFirst = panchangStats().misses();

        // 13.64 rounds to the same 0.1-degree grid cell as 13.63 (~11 km bucket)
        PanchangResult nearby = panchang.calculatePanchang(DAY.atStartOfDay(), 13.64, 79.43, "Renigunta", IST);
        long missesAfterNearby = panchangStats().misses();

        assertEquals(missesBefore + 1, missesAfterFirst);
        assertEquals(missesAfterFirst, missesAfterNearby, "nearby request must reuse the cached panchang");
        assertEquals("Renigunta", nearby.getPlaceName(), "the caller's place name is echoed back");
        assertEquals(13.64, nearby.getLatitude(), 1e-9);
        assertEquals(79.43, nearby.getLongitude(), 1e-9);

        // 13.66 rounds to the next grid cell -> a fresh computation
        panchang.calculatePanchang(DAY.atStartOfDay(), 13.66, 79.42, "Tirumala", IST);
        assertEquals(missesAfterNearby + 1, panchangStats().misses(), "outside the grid cell should miss");
    }

    @Test
    void differentDayOrTimezoneIsADifferentEntry() {
        panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        long misses = panchangStats().misses();

        panchang.calculatePanchang(DAY.plusDays(1).atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        assertEquals(misses + 1, panchangStats().misses(), "next day must recompute");

        panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", ZoneId.of("UTC"));
        assertEquals(misses + 2, panchangStats().misses(), "different timezone must recompute");
    }

    @Test
    void localeIsPartOfTheKeyBecauseNamesAreLocalised() {
        PanchangResult english = panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        long missesAfterEnglish = panchangStats().misses();

        LocaleContextHolder.setLocale(Locale.forLanguageTag("hi"));
        PanchangResult hindi = panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);

        assertEquals(missesAfterEnglish + 1, panchangStats().misses(), "hindi needs its own entry");
        assertNotEquals(english.getTithi().get(0).getTithiName(), hindi.getTithi().get(0).getTithiName(),
                "the hindi entry carries hindi names");
    }

    // ------------------------------------------------------------------ muhurta

    @Test
    void muhurtaIsComputedOncePerCityDay() {
        TtlCache.Stats before = (TtlCache.Stats) CalcCaches.stats().get("muhurta");
        MuhurtaResult first = muhurta.calculateMuhurta(DAY, TIRUPATI_LAT, TIRUPATI_LON, IST);
        TtlCache.Stats afterFirst = (TtlCache.Stats) CalcCaches.stats().get("muhurta");
        MuhurtaResult second = muhurta.calculateMuhurta(DAY, TIRUPATI_LAT, TIRUPATI_LON, IST);
        TtlCache.Stats afterSecond = (TtlCache.Stats) CalcCaches.stats().get("muhurta");

        assertEquals(before.misses() + 1, afterFirst.misses());
        assertEquals(afterFirst.misses(), afterSecond.misses(), "second call must not recompute");
        assertEquals(afterFirst.hits() + 1, afterSecond.hits());
        assertNotSame(first, second, "each caller gets its own copy of the cached result");
        assertEquals(first.getDayChoghadiya().size(), second.getDayChoghadiya().size(),
                "the copy carries the same choghadiya");
        assertEquals(first.getDayChoghadiya().get(0).getName(), second.getDayChoghadiya().get(0).getName());

        // Nearby coordinates hit the same bucket
        muhurta.calculateMuhurta(DAY, 13.64, 79.42, IST);
        assertEquals(afterSecond.misses(), ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).misses());

        // A different day is a miss
        muhurta.calculateMuhurta(DAY.plusDays(1), TIRUPATI_LAT, TIRUPATI_LON, IST);
        assertEquals(afterSecond.misses() + 1, ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).misses());
    }

    @Test
    void mutatingAReturnedMuhurtaCannotPoisonTheCache() {
        LocalDate day = DAY.plusDays(7);
        MuhurtaResult first = muhurta.calculateMuhurta(day, TIRUPATI_LAT, TIRUPATI_LON, IST);
        int daySize = first.getDayChoghadiya().size();
        int nightSize = first.getNightChoghadiya().size();
        int horaSize = first.getHoras().size();
        assertTrue(daySize > 0 && nightSize > 0 && horaSize > 0);

        // A caller mangles its own result object...
        first.getDayChoghadiya().clear();
        first.getNightChoghadiya().clear();
        first.getHoras().clear();
        first.setInauspiciousTimes(null);

        // ...the next caller must still see the intact cached computation.
        MuhurtaResult second = muhurta.calculateMuhurta(day, TIRUPATI_LAT, TIRUPATI_LON, IST);
        assertEquals(daySize, second.getDayChoghadiya().size(), "day choghadiya survived the mutation");
        assertEquals(nightSize, second.getNightChoghadiya().size(), "night choghadiya survived the mutation");
        assertEquals(horaSize, second.getHoras().size(), "horas survived the mutation");
        assertNotNull(second.getInauspiciousTimes(), "inauspicious times survived the mutation");
    }

    @Test
    void mutatingAReturnedPanchangListCannotPoisonTheCache() {
        LocalDate day = DAY.plusDays(9);
        PanchangResult first = panchang.calculatePanchang(day.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        int tithi = first.getTithi().size();
        int nakshatra = first.getNakshatra().size();
        int yoga = first.getYoga().size();
        int karana = first.getKarana().size();
        assertTrue(tithi > 0 && nakshatra > 0 && yoga > 0 && karana > 0);

        first.getTithi().clear();
        first.getNakshatra().clear();
        first.getYoga().clear();
        first.getKarana().clear();

        long missesBefore = panchangStats().misses();
        PanchangResult second = panchang.calculatePanchang(day.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        assertEquals(missesBefore, panchangStats().misses(), "must be served from the cache");
        assertEquals(tithi, second.getTithi().size(), "tithi list survived the mutation");
        assertEquals(nakshatra, second.getNakshatra().size(), "nakshatra list survived the mutation");
        assertEquals(yoga, second.getYoga().size(), "yoga list survived the mutation");
        assertEquals(karana, second.getKarana().size(), "karana list survived the mutation");
    }

    @Test
    void muhurtaRangeSearchReusesPerDayCacheEntries() {
        // Range searches iterate day by day and call calculateMuhurta internally; once a day is
        // cached a repeat search should not recompute the per-day results.
        LocalDateTime start = LocalDateTime.of(2031, 1, 15, 0, 0);
        LocalDateTime end = LocalDateTime.of(2031, 1, 18, 0, 0);

        muhurta.findMarriageMuhurta(start, end, TIRUPATI_LAT, TIRUPATI_LON, IST);
        long missesAfterFirst = ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).misses();
        muhurta.findMarriageMuhurta(start, end, TIRUPATI_LAT, TIRUPATI_LON, IST);
        long missesAfterSecond = ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).misses();

        assertEquals(missesAfterFirst, missesAfterSecond,
                "repeat range search must be served from the per-day cache");
    }

    @Test
    void statsAndClearExposeBothCaches() {
        panchang.calculatePanchang(DAY.atStartOfDay(), TIRUPATI_LAT, TIRUPATI_LON, "Tirupati", IST);
        muhurta.calculateMuhurta(DAY, TIRUPATI_LAT, TIRUPATI_LON, IST);
        assertEquals(1, panchangStats().entries());
        assertEquals(1, ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).entries());
        assertEquals(true, CalcCaches.stats().get("enabled"));

        CalcCaches.clear();
        assertEquals(0, panchangStats().entries());
        assertEquals(0, ((TtlCache.Stats) CalcCaches.stats().get("muhurta")).entries());
    }
}