package com.example.purnima.util;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import de.thmac.swisseph.SweDate;
import de.thmac.swisseph.SwissEph;
import de.thmac.swisseph.SweConst;
import de.thmac.swisseph.DblObj;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility class for astronomical calculations.
 * Provides accurate planetary positions and astronomical data for Vedic astrology.
 * Uses Swiss Ephemeris library for high precision.
 */
public class SwissEphCalculator {

    /** System property used to point at a Swiss Ephemeris data directory. */
    public static final String EPHE_PATH_PROPERTY = "purnima.ephe.path";

    /** Environment variable used to point at a Swiss Ephemeris data directory. */
    public static final String EPHE_PATH_ENV = "PURNIMA_EPHE_PATH";

    private static final Logger log = LoggerFactory.getLogger(SwissEphCalculator.class);

    /**
     * Resolved ephemeris directory, or an empty string when ephemeris data files are not
     * configured. Empty means the library uses its built-in Moshier ephemeris, which needs no
     * external files and degrades accuracy only slightly.
     */
    private static final String EPHE_PATH = resolveEphePath();

    // Planet name mapping
    private static final Map<String, Integer> PLANET_IDS = new HashMap<>();
    static {
        PLANET_IDS.put("Sun", SweConst.SE_SUN);
        PLANET_IDS.put("Moon", SweConst.SE_MOON);
        PLANET_IDS.put("Mercury", SweConst.SE_MERCURY);
        PLANET_IDS.put("Venus", SweConst.SE_VENUS);
        PLANET_IDS.put("Mars", SweConst.SE_MARS);
        PLANET_IDS.put("Jupiter", SweConst.SE_JUPITER);
        PLANET_IDS.put("Saturn", SweConst.SE_SATURN);
        PLANET_IDS.put("Rahu", SweConst.SE_MEAN_NODE); // Mean node for Rahu
        PLANET_IDS.put("Ketu", -1); // Ketu is opposite to Rahu
    }
    
    private static final ThreadLocal<SwissEph> sw = ThreadLocal.withInitial(() -> {
        SwissEph swObj = new SwissEph();
        // Always call swe_set_ephe_path, even with an empty string: it initialises internal
        // ephemeris state that the sidereal (Lahiri) ayanamsa depends on. Skipping it when no
        // data directory is configured changes the ayanamsa by ~0.88 degrees, which moves
        // nakshatra/yoga boundaries by about an hour. Covered by SwissEphCalculatorTest.
        swObj.swe_set_ephe_path(EPHE_PATH);
        swObj.swe_set_sid_mode(SweConst.SE_SIDM_LAHIRI, 0, 0);
        return swObj;
    });

    /**
     * Resolves the ephemeris directory from the system property or environment variable.
     * Missing, blank or non-existent values are treated as "not configured" so the app starts
     * cleanly on hosts that have no ephemeris data files (containers, CI, cloud).
     */
    private static String resolveEphePath() {
        String configured = System.getProperty(EPHE_PATH_PROPERTY);
        if (configured == null || configured.isBlank()) {
            configured = System.getenv(EPHE_PATH_ENV);
        }
        if (configured == null || configured.isBlank()) {
            log.info("No ephemeris directory configured (set -D{} or {}); using the built-in Moshier ephemeris.",
                    EPHE_PATH_PROPERTY, EPHE_PATH_ENV);
            return "";
        }
        File dir = new File(configured.trim());
        if (!dir.isDirectory()) {
            log.warn("Configured ephemeris directory '{}' does not exist or is not a directory; "
                    + "falling back to the built-in Moshier ephemeris.", configured);
            return "";
        }
        log.info("Using Swiss Ephemeris data files from '{}'.", dir.getAbsolutePath());
        return dir.getAbsolutePath();
    }

    /** @return true when a Swiss Ephemeris data directory is configured and readable. */
    public static boolean isEphemerisConfigured() {
        return !EPHE_PATH.isEmpty();
    }

    /** @return the resolved ephemeris directory, or an empty string when Moshier is in use. */
    public static String getEphemerisPath() {
        return EPHE_PATH;
    }
    
    /**
     * Calculate planetary position for a given date, time, and location.
     * Uses Swiss Ephemeris for accurate calculations.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @param planetName Name of the planet
     * @return PlanetaryPosition object containing longitude, latitude, distance, etc.
     */
    public static PlanetaryPosition calculatePlanetPosition(LocalDateTime dateTime, 
                                                          double latitude, double longitude, 
                                                          String planetName) {
        try {
            // Convert to Julian Day (UT)
            SweDate sd = getSweDate(dateTime);
            double julianDay = sd.getJulDay();
            
            // Get planet ID
            Integer planetId = PLANET_IDS.get(planetName);
            if (planetId == null) {
                throw new IllegalArgumentException("Unknown planet: " + planetName);
            }
            
            double[] xx = new double[6];
            StringBuffer serr = new StringBuffer();
            
            // Note: Native Topocentric (SEFLG_TOPOCTR) requires ephemeris files.
            // Since we might use Moshier fallback, we apply manual parallax correction.
            
            int flags = SweConst.SEFLG_SIDEREAL | SweConst.SEFLG_SPEED;
            
            // Handle Ketu separately (opposite of Rahu)
            if (planetName.equals("Ketu")) {
                planetId = SweConst.SE_MEAN_NODE;
                int ret = sw.get().swe_calc_ut(julianDay, planetId, flags, xx, serr);
                if (ret < 0) {
                    throw new RuntimeException("SwissEph error: " + serr.toString());
                }
                // Ketu is 180 degrees from Rahu
                xx[0] = (xx[0] + 180) % 360;
            } else {
            int ret = sw.get().swe_calc_ut(julianDay, planetId, flags, xx, serr);
                if (ret < 0) {
                    throw new RuntimeException("SwissEph error: " + serr.toString());
                }
                
                // Apply Topocentric Correction manually (Parallax)
                // This is critical for Moon to match surface observations (like Drik Panchang)
                if (planetName != null && !planetName.equals("Rahu") && !planetName.equals("Ketu")) {
                    applyTopocentricCorrection(xx, julianDay, latitude, longitude);
                }
            }
            
            return new PlanetaryPosition(
                planetName,
                xx[0], // Longitude
                xx[1], // Latitude
                xx[2], // Distance
                xx[3], // Longitude speed
                xx[4], // Latitude speed
                xx[5]  // Distance speed
            );
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating position for " + planetName, e);
        }
    }
    
    /**
     * Calculate ascendant (Lagna) for a given date, time, and location.
     * Uses Swiss Ephemeris house calculation.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return Ascendant in degrees (0-360)
     */
    public static double calculateAscendant(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            SweDate sd = getSweDate(dateTime);
            double julianDay = sd.getJulDay();
            
            double[] cusps = new double[13];
            double[] ascmc = new double[10];
            int flags = SweConst.SEFLG_SIDEREAL;
            
            // 'P' for Placidus, though for Ascendant it doesn't matter much which system, 
            // but we need to pass a system. Vedic often uses Whole Sign or Equal House for charts,
            // but the Ascendant point is the same.
            int ret = sw.get().swe_houses(julianDay, flags, latitude, longitude, 'P', cusps, ascmc);
            
            if (ret < 0) {
                throw new RuntimeException("SwissEph error calculating houses");
            }
            
            return ascmc[0]; // Ascendant is the first element in ascmc
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating ascendant", e);
        }
    }
    
    /**
     * Calculate house cusps for a given date, time, and location.
     * Uses Placidus house system (common default, though Vedic often uses others).
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return Array of 12 house cusps in degrees
     */
    public static double[] calculateHouseCusps(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            SweDate sd = getSweDate(dateTime);
            double julianDay = sd.getJulDay();
            
            double[] cusps = new double[13];
            double[] ascmc = new double[10];
            int flags = SweConst.SEFLG_SIDEREAL;
            
            // using Placidus ('P')
            sw.get().swe_houses(julianDay, flags, latitude, longitude, 'P', cusps, ascmc);
            
            double[] result = new double[12];
            // SwissEph returns cusps 1-12 in indices 1-12
            System.arraycopy(cusps, 1, result, 0, 12);
            
            return result;
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating house cusps", e);
        }
    }
    
    /**
     * Calculate lunar phase (Tithi) for a given date, time, and location.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return LunarPhase object containing tithi information
     */
    public static LunarPhase calculateLunarPhase(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            // Get Sun and Moon positions
            PlanetaryPosition sunPos = calculatePlanetPosition(dateTime, latitude, longitude, "Sun");
            PlanetaryPosition moonPos = calculatePlanetPosition(dateTime, latitude, longitude, "Moon");
            
            // Calculate lunar phase
            double lunarPhase = moonPos.getLongitude() - sunPos.getLongitude();
            if (lunarPhase < 0) {
                lunarPhase += 360;
            }
            
            // Calculate tithi (1-30)
            int tithi = (int) Math.floor(lunarPhase / 12) + 1;
            if (tithi > 30) tithi = 30;
            
            // Determine paksha (Shukla or Krishna)
            boolean isShuklaPaksha = lunarPhase < 180;
            
            return new LunarPhase(tithi, lunarPhase, isShuklaPaksha);
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating lunar phase", e);
        }
    }
    
    /**
     * Calculate Nakshatra for a given date, time, and location.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return NakshatraInfo object containing nakshatra details
     */
    public static NakshatraInfo calculateNakshatra(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            // Get Moon position
            PlanetaryPosition moonPos = calculatePlanetPosition(dateTime, latitude, longitude, "Moon");
            
            // Calculate nakshatra (1-27)
            double moonLongitude = moonPos.getLongitude();
            int nakshatraNumber = (int) Math.floor(moonLongitude * 27 / 360) + 1;
            if (nakshatraNumber > 27) nakshatraNumber = 27;
            
            // Calculate degree within nakshatra
            double degreeInNakshatra = (moonLongitude * 27 / 360 - (nakshatraNumber - 1)) * 13.333333;
            
            return new NakshatraInfo(nakshatraNumber, degreeInNakshatra);
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating nakshatra", e);
        }
    }
    
    /**
     * Convert LocalDateTime to SweDate.
     * 
     * @param dateTime LocalDateTime
     * @return SweDate object
     */
    private static SweDate getSweDate(LocalDateTime dateTime) {
        // Assuming input is system default, convert to UT for SwissEph if needed
        // For simplicity, we'll treat the input as local time and let the user handle timezone
        // But SwissEph expects UT. Ideally, we should convert.
        // Here we assume the input LocalDateTime is effectively what we want to calculate for.
        // A robust implementation would take a ZonedDateTime or OffsetDateTime.
        
        int year = dateTime.getYear();
        int month = dateTime.getMonthValue();
        int day = dateTime.getDayOfMonth();
        double hour = dateTime.getHour() + dateTime.getMinute() / 60.0 + dateTime.getSecond() / 3600.0;
        
        return new SweDate(year, month, day, hour);
    }
    
    /**
     * Convert LocalDateTime to Julian Day.
     * 
     * @param dateTime LocalDateTime
     * @return Julian Day number
     */
    public static double dateTimeToJulianDay(LocalDateTime dateTime) {
        return getSweDate(dateTime).getJulDay();
    }
    
    /**
     * Convert Julian Day to LocalDateTime.
     * 
     * @param julianDay Julian Day number
     * @param zoneId Time zone
     * @return LocalDateTime
     */
    public static LocalDateTime julianDayToDateTime(double julianDay, ZoneId zoneId) {
        SweDate sd = new SweDate(julianDay);
        int year = sd.getYear();
        int month = sd.getMonth();
        int day = sd.getDay();
        double hourVal = sd.getHour();
        
        int hour = (int) hourVal;
        int minute = (int) ((hourVal - hour) * 60);
        int second = (int) ((((hourVal - hour) * 60) - minute) * 60);
        
        return LocalDateTime.of(year, month, day, hour, minute, second);
    }
    
    /**
     * Represents planetary position data.
     */
    public static class PlanetaryPosition {
        private final String planetName;
        private final double longitude;
        private final double latitude;
        private final double distance;
        private final double longitudeSpeed;
        private final double latitudeSpeed;
        private final double distanceSpeed;
        
        public PlanetaryPosition(String planetName, double longitude, double latitude, 
                               double distance, double longitudeSpeed, double latitudeSpeed, 
                               double distanceSpeed) {
            this.planetName = planetName;
            this.longitude = longitude;
            this.latitude = latitude;
            this.distance = distance;
            this.longitudeSpeed = longitudeSpeed;
            this.latitudeSpeed = latitudeSpeed;
            this.distanceSpeed = distanceSpeed;
        }
        
        // Getters
        public String getPlanetName() { return planetName; }
        public double getLongitude() { return longitude; }
        public double getLatitude() { return latitude; }
        public double getDistance() { return distance; }
        public double getLongitudeSpeed() { return longitudeSpeed; }
        public double getLatitudeSpeed() { return latitudeSpeed; }
        public double getDistanceSpeed() { return distanceSpeed; }
        
        /**
         * Check if the planet is retrograde (moving backwards).
         */
        public boolean isRetrograde() {
            return longitudeSpeed < 0;
        }
    }
    
    /**
     * Represents lunar phase (Tithi) information.
     */
    public static class LunarPhase {
        private final int tithi;
        private final double lunarPhase;
        private final boolean isShuklaPaksha;
        
        public LunarPhase(int tithi, double lunarPhase, boolean isShuklaPaksha) {
            this.tithi = tithi;
            this.lunarPhase = lunarPhase;
            this.isShuklaPaksha = isShuklaPaksha;
        }
        
        // Getters
        public int getTithi() { return tithi; }
        public double getLunarPhase() { return lunarPhase; }
        public boolean isShuklaPaksha() { return isShuklaPaksha; }
    }
    
    /**
     * Calculate Yoga for a given date, time, and location.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return YogaInfo object containing yoga details
     */
    public static YogaInfo calculateYoga(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            // Get Sun and Moon positions
            PlanetaryPosition sunPos = calculatePlanetPosition(dateTime, latitude, longitude, "Sun");
            PlanetaryPosition moonPos = calculatePlanetPosition(dateTime, latitude, longitude, "Moon");
            
            // Calculate Yoga
            // Yoga is based on the sum of Sun and Moon longitudes
            double sumLongitude = sunPos.getLongitude() + moonPos.getLongitude();
            if (sumLongitude >= 360) {
                sumLongitude -= 360;
            }
            
            // There are 27 Yogas, each 13 degrees 20 minutes (13.3333 degrees)
            int yogaNumber = (int) Math.floor(sumLongitude / 13.333333333) + 1;
            if (yogaNumber > 27) yogaNumber = 27;
            
            return new YogaInfo(yogaNumber);
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating yoga", e);
        }
    }

    /**
     * Represents Yoga information.
     */
    public static class YogaInfo {
        private final int yogaNumber;
        
        public YogaInfo(int yogaNumber) {
            this.yogaNumber = yogaNumber;
        }
        
        // Getters
        public int getYogaNumber() { return yogaNumber; }
    }

    /**
     * Represents Nakshatra information.
     */
    public static class NakshatraInfo {
        private final int nakshatraNumber;
        private final double degreeInNakshatra;
        
        public NakshatraInfo(int nakshatraNumber, double degreeInNakshatra) {
            this.nakshatraNumber = nakshatraNumber;
            this.degreeInNakshatra = degreeInNakshatra;
        }
        
        // Getters
        public int getNakshatraNumber() { return nakshatraNumber; }
        public double getDegreeInNakshatra() { return degreeInNakshatra; }
    }
    /**
     * Calculate Karana for a given date, time, and location.
     * 
     * @param dateTime Date and time
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @return KaranaInfo object containing karana details
     */
    public static KaranaInfo calculateKarana(LocalDateTime dateTime, double latitude, double longitude) {
        try {
            // Get Sun and Moon positions
            PlanetaryPosition sunPos = calculatePlanetPosition(dateTime, latitude, longitude, "Sun");
            PlanetaryPosition moonPos = calculatePlanetPosition(dateTime, latitude, longitude, "Moon");
            
            // Calculate lunar phase
            double lunarPhase = moonPos.getLongitude() - sunPos.getLongitude();
            if (lunarPhase < 0) {
                lunarPhase += 360;
            }
            
            // Calculate Karana (1-60)
            // Each Karana is 6 degrees
            int karanaNumber = (int) Math.floor(lunarPhase / 6) + 1;
            if (karanaNumber > 60) karanaNumber = 60;
            
            return new KaranaInfo(karanaNumber);
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating karana", e);
        }
    }

    /**
     * Represents Karana information.
     */
    public static class KaranaInfo {
        private final int karanaNumber;
        
        public KaranaInfo(int karanaNumber) {
            this.karanaNumber = karanaNumber;
        }
        
        // Getters
        public int getKaranaNumber() { return karanaNumber; }
    }
    /**
     * Get Ayanamsa for a specific date.
     * 
     * @param dateTime Date and time
     * @return Ayanamsa value in degrees
     */
    public static double getAyanamsa(LocalDateTime dateTime) {
        double julianDay = dateTimeToJulianDay(dateTime);
        return sw.get().swe_get_ayanamsa_ut(julianDay);
    }

    /**
     * Calculate rise or set time for a planet.
     * 
     * @param dateTime Date and time (for the day of calculation)
     * @param latitude Latitude of the location
     * @param longitude Longitude of the location
     * @param planetId SwissEph planet ID
     * @param flag Rise/Set flag (SweConst.SE_CALC_RISE or SweConst.SE_CALC_SET)
     * @return LocalDateTime of the rise or set, or null if it doesn't occur
     */
    public static LocalDateTime calculateRiseSet(LocalDateTime dateTime, double latitude, double longitude, int planetId, int flag) {
        try {
            SweDate sd = getSweDate(dateTime);
            double julianDay = sd.getJulDay();
            
            // geopos: longitude, latitude, height
            double[] geopos = new double[] {longitude, latitude, 0};
            DblObj tres = new DblObj();
            StringBuffer serr = new StringBuffer();
            
            // SEFLG_SWIEPH: use Swiss Ephemeris
            // SE_BIT_DISC_CENTER: center of disc (standard for rise/set often uses center or limb, 
            // but for simple astrological use, center is often sufficient or we can use SE_BIT_DISC_BOTTOM for apparent rise)
            // However, standard Hindu sunrise is often defined as the appearance of the upper limb (or center depending on tradition).
            // Let's use default (center) for now, or refine if needed. 
            // Actually, for "Sunrise", it's usually upper limb. 
            // SweConst.SE_BIT_DISC_CENTER is 0 (default).
            // SweConst.SE_BIT_NO_REFRACTION can be used to ignore refraction.
            
            // We will use default flags for now which usually implies center of body and refraction included.
            // For more precision matching standard almanacs, we might need specific flags.
            int flags = SweConst.SEFLG_SWIEPH; 
            
            int ret = sw.get().swe_rise_trans(julianDay, planetId, null, flags, flag, geopos, 0, 0, tres, serr);
            
            if (ret < 0) {
                // Error or event does not occur
                return null;
            }
            
            return julianDayToDateTime(tres.val, ZoneId.systemDefault());
            
        } catch (Exception e) {
            throw new RuntimeException("Error calculating rise/set", e);
        }
    }

    public static LocalDateTime calculateSunrise(LocalDateTime dateTime, double latitude, double longitude) {
        return calculateRiseSet(dateTime, latitude, longitude, SweConst.SE_SUN, SweConst.SE_CALC_RISE);
    }

    public static LocalDateTime calculateSunset(LocalDateTime dateTime, double latitude, double longitude) {
        return calculateRiseSet(dateTime, latitude, longitude, SweConst.SE_SUN, SweConst.SE_CALC_SET);
    }

    public static LocalDateTime calculateMoonrise(LocalDateTime dateTime, double latitude, double longitude) {
        return calculateRiseSet(dateTime, latitude, longitude, SweConst.SE_MOON, SweConst.SE_CALC_RISE);
    }

    public static LocalDateTime calculateMoonset(LocalDateTime dateTime, double latitude, double longitude) {
        return calculateRiseSet(dateTime, latitude, longitude, SweConst.SE_MOON, SweConst.SE_CALC_SET);
    }

    private static void applyTopocentricCorrection(double[] xx, double julianDay, double latitude, double longitude) {
        // 1. Get True Obliquity (Epsilon)
        double[] epsi = new double[6];
        sw.get().swe_calc_ut(julianDay, SweConst.SE_ECL_NUT, 0, epsi, new StringBuffer());
        double epsilon = epsi[0]; // True obliquity
        
        // 2. Convert Ecliptic (Lon, Lat, Dist) to Equatorial (RA, Dec, Dist)
        double lon = xx[0];
        double lat = xx[1];
        double dist = xx[2];
        
        double[] eq = eclipticToEquatorial(lon, lat, dist, epsilon);
        double ra = eq[0];
        double dec = eq[1];
        // dist is same
        
        // 3. Calculate Local Sidereal Time (LST)
        double gst = getGMST(julianDay);
        double lst = (gst + longitude); // Degrees (GMST in degrees)
        // Normalize LST
        while (lst < 0) lst += 360;
        while (lst >= 360) lst -= 360;
        
        // 4. Parallax Calculation (Vector subtraction)
        double rEarth = 1.0 / 23454.7910; // Earth Radius in AU
        double f = 1.0 / 298.257223563; // Flattening
        double phi = Math.toRadians(latitude);
        // Geocentric latitude of observer
        double u = Math.atan((1 - f) * Math.tan(phi));
        double sinU = Math.sin(u);
        double cosU = Math.cos(u);
        double lstRad = Math.toRadians(lst);
        
        // Observer Position in Equatorial Cartesian (in AU)
        double xObs = rEarth * cosU * Math.cos(lstRad);
        double yObs = rEarth * cosU * Math.sin(lstRad);
        double zObs = rEarth * sinU; 
        
        // Object Position in Equatorial Cartesian
        double raRad = Math.toRadians(ra);
        double decRad = Math.toRadians(dec);
        double xObj = dist * Math.cos(decRad) * Math.cos(raRad);
        double yObj = dist * Math.cos(decRad) * Math.sin(raRad);
        double zObj = dist * Math.sin(decRad);
        
        // Topocentric Position
        double xTopo = xObj - xObs;
        double yTopo = yObj - yObs;
        double zTopo = zObj - zObs;
        
        // Convert back to Spherical Equatorial (RA', Dec', Dist')
        double distTopo = Math.sqrt(xTopo*xTopo + yTopo*yTopo + zTopo*zTopo);
        double zTopoRatio = zTopo / distTopo;
        if (zTopoRatio > 1.0) zTopoRatio = 1.0;
        if (zTopoRatio < -1.0) zTopoRatio = -1.0;
        double decTopoRad = Math.asin(zTopoRatio);
        double raTopoRad = Math.atan2(yTopo, xTopo);
        
        double raTopo = Math.toDegrees(raTopoRad);
        double decTopo = Math.toDegrees(decTopoRad);
        // Normalize RA
        if (raTopo < 0) raTopo += 360;
        
        // 5. Convert Equatorial (Topo) back to Ecliptic (Topo)
        double[] eclTopo = equatorialToEcliptic(raTopo, decTopo, distTopo, epsilon);
        
        // Update result
        xx[0] = eclTopo[0]; // Longitude
        xx[1] = eclTopo[1]; // Latitude
        xx[2] = eclTopo[2]; // Distance
    }
    
    // Helper: Convert Ecliptic to Equatorial
    private static double[] eclipticToEquatorial(double lon, double lat, double dist, double epsilon) {
        double lonRad = Math.toRadians(lon);
        double latRad = Math.toRadians(lat);
        double epsRad = Math.toRadians(epsilon);
        
        double x = Math.cos(latRad) * Math.cos(lonRad);
        double y = Math.cos(latRad) * Math.sin(lonRad);
        double z = Math.sin(latRad);
        
        // Rotate around X axis by -epsilon
        // x' = x
        // y' = y cos(eps) - z sin(eps)
        // z' = y sin(eps) + z cos(eps)
        
        double xp = x;
        double yp = y * Math.cos(epsRad) - z * Math.sin(epsRad);
        double zp = y * Math.sin(epsRad) + z * Math.cos(epsRad);
        
        double raRad = Math.atan2(yp, xp);
        double decRad = Math.asin(zp);
        
        double ra = Math.toDegrees(raRad);
        double dec = Math.toDegrees(decRad);
        if (ra < 0) ra += 360;
        
        return new double[] {ra, dec, dist};
    }
    
    // Helper: Convert Equatorial to Ecliptic
    private static double[] equatorialToEcliptic(double ra, double dec, double dist, double epsilon) {
         double raRad = Math.toRadians(ra);
         double decRad = Math.toRadians(dec);
         double epsRad = Math.toRadians(epsilon);
         
         double x = Math.cos(decRad) * Math.cos(raRad);
         double y = Math.cos(decRad) * Math.sin(raRad);
         double z = Math.sin(decRad);
         
         // Rotate around X axis by +epsilon
         // x' = x
         // y' = y cos(eps) + z sin(eps)
         // z' = -y sin(eps) + z cos(eps)
         
         double xp = x;
         double yp = y * Math.cos(epsRad) + z * Math.sin(epsRad);
         double zp = -y * Math.sin(epsRad) + z * Math.cos(epsRad);
         
         double lonRad = Math.atan2(yp, xp);
         double latRad = Math.asin(zp);
         
         double lon = Math.toDegrees(lonRad);
         double lat = Math.toDegrees(latRad);
         if (lon < 0) lon += 360;
         
         return new double[] {lon, lat, dist};
    }
    
    // Helper: Calculate GMST in degrees
    private static double getGMST(double julianDay) {
        double d = julianDay - 2451545.0;
        double t = d / 36525.0;
        double gmst = 280.46061837 + 360.98564736629 * d + 0.000387933 * t*t - t*t*t / 38710000.0;
        while (gmst < 0) gmst += 360;
        while (gmst >= 360) gmst -= 360;
        return gmst;
    }
} 