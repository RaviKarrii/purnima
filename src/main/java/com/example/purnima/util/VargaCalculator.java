package com.example.purnima.util;

import com.example.purnima.api.ChartGenerator.VargaType;
import com.example.purnima.model.Rashi;

/**
 * Divisional chart (varga) mapping: a planet's sign in a divisional chart is a pure function of
 * its rashi and its degree within that rashi. No ephemeris call is needed — a divisional chart is
 * an arithmetic projection of the rashi chart, not a chart for a different moment in time.
 *
 * <p>Rules follow Brihat Parashara Hora Shastra for each varga. Signs are indexed from
 * Aries = 0 to Pisces = 11. "Odd signs" are the 1st, 3rd, ... (Aries, Gemini, Leo, ...), i.e.
 * {@code rashi.ordinal() % 2 == 0}. Boundaries use floor arithmetic and are clamped so that
 * 29.9999° lands in the last division.
 */
public final class VargaCalculator {

    private VargaCalculator() {
    }

    /**
     * Sign occupied in the divisional chart, as an index 0-11 (Aries = 0).
     *
     * @param rashi        the rashi (D-1 sign) the planet is in
     * @param degreeInSign degree within that sign, 0 to 30
     * @param type         varga to project into
     */
    public static int vargaSignIndex(Rashi rashi, double degreeInSign, VargaType type) {
        int r = rashi.ordinal();
        boolean oddSign = (r % 2 == 0);
        double deg = clampDegree(degreeInSign);

        return switch (type) {
            case RASHI -> r;

            // D-2: first half maps to Leo for odd signs, Cancer for even signs; second half the other way round.
            case HORA -> {
                boolean firstHalf = deg < 15.0;
                if (oddSign) yield firstHalf ? Rashi.SINH.ordinal() : Rashi.KARK.ordinal();
                yield firstHalf ? Rashi.KARK.ordinal() : Rashi.SINH.ordinal();
            }

            // D-3: 1st part = same sign, 2nd = 5th from it, 3rd = 9th from it.
            case DREKKANA -> (r + part(deg, 3) * 4) % 12;

            // D-4: same sign, 4th, 7th, 10th (every third sign from the rashi).
            case CHATURTHAMSA -> (r + part(deg, 4) * 3) % 12;

            // D-7: odd signs count from the rashi itself, even signs from the 7th from it.
            case SAPTAMSA -> (base(oddSign, r, 6) + part(deg, 7)) % 12;

            // D-9: movable signs start their navamsas from the sign itself, fixed signs from the 9th,
            // dual signs from the 5th; (r * 9 + part) mod 12 encodes all three: Aries->Aries,
            // Taurus->Capricorn, Gemini->Libra, Cancer->Cancer, Capricorn->Capricorn, ...
            case NAVAMSA -> (r * 9 + part(deg, 9)) % 12;

            // D-10: odd signs count from the rashi itself, even signs from the 9th from it.
            case DASHAMSA -> (base(oddSign, r, 8) + part(deg, 10)) % 12;

            // D-12: count from the rashi itself.
            case DWADASHAMSA -> (r + part(deg, 12)) % 12;

            // D-16: movable signs start from Aries, fixed from Leo, dual from Sagittarius.
            case SHODASHAMSA -> (r * 16 + part(deg, 16)) % 12;

            // D-20: movable signs start from Aries, fixed from Sagittarius, dual from Leo.
            case VIMSAMSA -> (r * 20 + part(deg, 20)) % 12;

            // D-24: odd signs count from Leo, even signs from Cancer.
            case CHATURVIMSAMSA -> ((oddSign ? Rashi.SINH.ordinal() : Rashi.KARK.ordinal()) + part(deg, 24)) % 12;

            // D-27: fire signs start from Aries, earth from Cancer, air from Libra, water from Capricorn.
            case SAPTAVIMSAMSA -> (r * 27 + part(deg, 27)) % 12;

            // D-30: five unequal parts whose rulers are Mars, Saturn, Mercury, Jupiter, Venus.
            // Odd signs run in that order (Aries, Aquarius, Gemini, Sagittarius, Libra);
            // even signs run in the reverse order (Taurus, Virgo, Pisces, Capricorn, Scorpio).
            case TRIMSAMSA -> trimsamsaSignIndex(oddSign, deg);

            // D-40: odd signs count from Aries, even signs from Libra.
            case KHAVEDAMSA -> ((oddSign ? 0 : 6) + part(deg, 40)) % 12;

            // D-45: movable signs count from Aries, fixed from Leo, dual from Sagittarius.
            case AKSHAVEDAMSA -> ((r % 3) * 4 + part(deg, 45)) % 12;

            // D-60: count from the rashi itself.
            case SHASTIAMSA -> (r + part(deg, 60)) % 12;
        };
    }

    private static int trimsamsaSignIndex(boolean oddSign, double deg) {
        if (oddSign) {
            if (deg < 5) return Rashi.MESH.ordinal();          // Mars
            if (deg < 10) return Rashi.KUMBH.ordinal();        // Saturn
            if (deg < 18) return Rashi.MITHUN.ordinal();       // Mercury
            if (deg < 25) return Rashi.DHANU.ordinal();        // Jupiter
            return Rashi.TULA.ordinal();                       // Venus
        }
        if (deg < 5) return Rashi.VRISHABH.ordinal();          // Venus
        if (deg < 12) return Rashi.KANYA.ordinal();            // Mercury
        if (deg < 20) return Rashi.MEEN.ordinal();             // Jupiter
        if (deg < 25) return Rashi.MAKAR.ordinal();            // Saturn
        return Rashi.VRISHCHIK.ordinal();                      // Mars
    }

    /** Part index (0-based) of a degree within a sign divided into {@code divisions} equal arcs. */
    private static int part(double deg, int divisions) {
        int p = (int) Math.floor(deg / (30.0 / divisions));
        return Math.min(p, divisions - 1);
    }

    /** Starting sign for the odd/even-counted vargas: odd signs from the rashi, even from {@code offset} signs ahead. */
    private static int base(boolean oddSign, int r, int evenOffset) {
        return oddSign ? r : (r + evenOffset) % 12;
    }

    private static double clampDegree(double degreeInSign) {
        if (Double.isNaN(degreeInSign) || degreeInSign < 0) return 0;
        return Math.min(degreeInSign, 30.0);
    }
}