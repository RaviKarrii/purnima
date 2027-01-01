package com.example.purnima.util;

/**
 * Nakshatra (lunar mansion) math on sidereal ecliptic longitudes.
 *
 * <p>The 27 nakshatras span 360° in equal 13°20′ arcs, each split into four padas of 3°20′.
 * The Vimshottari dasha sequence and every nakshatra-based timing rule hang off the Moon's
 * nakshatra, so this mapping is shared by the chart and dasha code paths.
 */
public final class Nakshatra {

    public static final int COUNT = 27;

    /** Width of one nakshatra in degrees (13°20′). */
    public static final double SPAN = 360.0 / COUNT;

    /** Width of one pada in degrees (3°20′). */
    public static final double PADA_SPAN = SPAN / 4.0;

    private static final String[] NAMES = {
            "Ashwini", "Bharani", "Krittika", "Rohini", "Mrigashira", "Ardra", "Punarvasu",
            "Pushya", "Ashlesha", "Magha", "Purva Phalguni", "Uttara Phalguni", "Hasta",
            "Chitra", "Swati", "Vishakha", "Anuradha", "Jyeshtha", "Mula", "Purva Ashadha",
            "Uttara Ashadha", "Shravana", "Dhanishta", "Shatabhisha", "Purva Bhadrapada",
            "Uttara Bhadrapada", "Revati"
    };

    /** Vimshottari lords repeat every nine nakshatras: Ketu, Venus, Sun, Moon, Mars, Rahu, Jupiter, Saturn, Mercury. */
    private static final String[] LORDS = {
            "Ketu", "Venus", "Sun", "Moon", "Mars", "Rahu", "Jupiter", "Saturn", "Mercury"
    };

    private Nakshatra() {
    }

    /**
     * Result of placing one sidereal longitude in the nakshatra grid.
     *
     * @param number             nakshatra number, 1-27 (Ashwini = 1)
     * @param name               English name of the nakshatra
     * @param pada               pada (quarter), 1-4
     * @param lord               Vimshottari lord of the nakshatra
     * @param degreeInNakshatra  degrees elapsed within the nakshatra (0 to 13.333...)
     */
    public record Info(int number, String name, int pada, String lord, double degreeInNakshatra) {
    }

    /**
     * Place a sidereal longitude into the nakshatra grid.
     *
     * @param siderealLongitude Lahiri sidereal longitude in degrees (any value, normalised mod 360)
     */
    public static Info of(double siderealLongitude) {
        double norm = siderealLongitude % 360.0;
        if (norm < 0) norm += 360.0;

        int index = (int) Math.floor(norm / SPAN);
        if (index >= COUNT) index = COUNT - 1; // 359.9999... rounds into a 28th bucket

        double degreeInNakshatra = norm - index * SPAN;
        int pada = (int) Math.floor(degreeInNakshatra / PADA_SPAN) + 1;
        if (pada > 4) pada = 4;

        return new Info(index + 1, NAMES[index], pada, LORDS[index % LORDS.length], degreeInNakshatra);
    }
}