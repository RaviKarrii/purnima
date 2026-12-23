package com.example.purnima;

import com.example.purnima.model.MuhurtaResult;
import com.example.purnima.service.DefaultMuhurtaCalculator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Regression test for the muhurta times of the very first calculation.
 *
 * <p>A freshly constructed calculator owns a fresh Swiss Ephemeris handle. Before that handle was
 * initialised with {@code swe_set_ephe_path}, the first {@code swe_rise_trans} call of the process
 * returned a zero Julian day, so the first {@code /api/muhurta/calculate} request after every
 * restart reported year -4712 timings while later requests were correct. Building a new calculator
 * per test reproduces that "first call" state regardless of what other tests already ran.
 */
public class MuhurtaFirstCallTest {

    @Test
    public void firstCallAfterStartupReturnsRequestedDate() {
        DefaultMuhurtaCalculator calculator = new DefaultMuhurtaCalculator();

        LocalDate date = LocalDate.of(2026, 12, 23);
        MuhurtaResult result = calculator.calculateMuhurta(date, 17.385, 78.4867, ZoneId.of("Asia/Kolkata"));

        assertNotNull(result);
        assertNotNull(result.getDayChoghadiya());
        assertEquals(8, result.getDayChoghadiya().size());

        LocalDateTime firstStart = result.getDayChoghadiya().get(0).getStartTime();
        assertEquals(date, firstStart.toLocalDate(),
                "first slot must fall on the requested date, was " + firstStart);

        // Sunrise must land in the early morning, not in the Julian-day epoch.
        assertEquals(6, firstStart.getHour(), 1,
                "day choghadiya starts at sunrise, was " + firstStart);
    }
}
