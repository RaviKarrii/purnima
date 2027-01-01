package com.example.purnima.service;

import com.example.purnima.api.ChartGenerator;
import com.example.purnima.model.BirthData;
import com.example.purnima.model.ChartResult;
import com.example.purnima.model.Planet;
import com.example.purnima.model.Rashi;
import com.example.purnima.util.Nakshatra;
import com.example.purnima.util.SwissEphCalculator;
import com.example.purnima.util.SwissEphCalculator.PlanetaryPosition;
import com.example.purnima.util.VargaCalculator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Accurate implementation of ChartGenerator using Swiss Ephemeris.
 * Provides real astronomical calculations for planetary positions and chart generation.
 */
@Service
public class AccurateChartGenerator implements ChartGenerator {

    private final MessageSource messageSource;

    @Autowired
    public AccurateChartGenerator(MessageSource messageSource) {
        this.messageSource = messageSource;
    }
    
    @Override
    public ChartResult generateBirthChart(BirthData birthData) {
        // Birth data is local clock time; astronomy needs the UTC instant, adjusted for the
        // birth-place timezone. Whole-sign houses are laid out from the sidereal lagna.
        LocalDateTime utc = toUtc(birthData);
        double lagna = SwissEphCalculator.calculateAscendant(utc, birthData.getLatitude(), birthData.getLongitude());
        boolean[] fallbackUsed = {false};
        ChartResult.PlanetaryPosition[] planetaryPositions =
                buildPlanetaryPositions(birthData, utc, lagna, fallbackUsed);
        ChartResult.House[] houses;
        if (fallbackUsed[0]) {
            // Ephemeris unavailable even in fallback: derive houses from the fallback lagna so the
            // chart stays internally consistent instead of mixing a real lagna with guessed signs.
            System.err.println("Warning: Using fallback house calculation");
            houses = generateFallbackHouses(birthData, planetaryPositions);
        } else {
            houses = buildWholeSignHouses(lagna, planetaryPositions);
        }
        return new ChartResult(birthData, planetaryPositions, houses);
    }

    @Override
    public ChartResult generateCompatibilityChart(BirthData maleBirthData, BirthData femaleBirthData) {
        // There is no single-house chart for two people: kundali milan compares two charts
        // (traditionally the bride's chart against the groom's Moon) and reports the eight kootas.
        // Returning one person's birth chart under a "compatibility" label would be a fake result.
        throw new UnsupportedOperationException(
                "Compatibility is not a single chart: use AsthakootCalculator.calculateAsthakoot(male, female) " +
                "for the eight-fold koota match, or generate both birth charts separately.");
    }

    @Override
    public ChartResult generateTransitChart(BirthData birthData, LocalDateTime transitDateTime) {
        // Transit chart: planets at the transit moment, placed in the NATAL houses
        // (houses counted from the natal lagna, whole-sign). transitDateTime is local clock time
        // at the birth place, matching the convention of BirthData.
        LocalDateTime natalUtc = toUtc(birthData);
        double natalLagna = SwissEphCalculator.calculateAscendant(natalUtc, birthData.getLatitude(), birthData.getLongitude());
        ZoneId zone = zoneOf(birthData);
        LocalDateTime transitUtc = transitDateTime.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();

        BirthData transitData = new BirthData(
            transitDateTime,
            birthData.getLatitude(),
            birthData.getLongitude(),
            birthData.getPlaceName() + " (Transit)",
            zone
        );

        Locale locale = LocaleContextHolder.getLocale();
        int natalLagnaSign = signIndex(natalLagna);
        List<ChartResult.PlanetaryPosition> positions = new ArrayList<>();
        for (PlanetSample sample : samplePlanets(transitUtc, birthData.getLatitude(), birthData.getLongitude())) {
            positions.add(buildPosition(sample, natalLagnaSign, locale));
        }
        ChartResult.PlanetaryPosition[] positionArray = positions.toArray(new ChartResult.PlanetaryPosition[0]);
        ChartResult.House[] houses = buildWholeSignHouses(natalLagna, positionArray);
        return new ChartResult(transitData, positionArray, houses);
    }

    @Override
    public ChartResult generateHoroscopeChart(BirthData birthData, PeriodType periodType, LocalDateTime startDate) {
        // A period horoscope is the transit chart at the start of the period.
        return generateTransitChart(birthData, startDate);
    }

    @Override
    public ChartResult generatePlanetaryPositionChart(double latitude, double longitude) {
        // Current sidereal planetary positions at the given place.
        BirthData currentData = new BirthData(
            LocalDateTime.now(ZoneOffset.UTC), latitude, longitude, "Current Positions", ZoneOffset.UTC);
        return generateBirthChart(currentData);
    }
    
    @Override
    public String generateChartInFormat(ChartResult chartResult, ChartFormat format) {
        switch (format) {
            case TEXT:
                return generateTextFormat(chartResult);
            case JSON:
                return generateJsonFormat(chartResult);
            case XML:
                return generateXmlFormat(chartResult);
            case HTML:
                return generateHtmlFormat(chartResult);
            case CSV:
                return generateCsvFormat(chartResult);
            default:
                return generateTextFormat(chartResult);
        }
    }
    
    private String generateTextFormat(ChartResult chartResult) {
        StringBuilder sb = new StringBuilder();
        sb.append("Birth Chart Summary\n");
        sb.append("===================\n\n");
        sb.append("Name: ").append(chartResult.getBirthData().getPlaceName()).append("\n");
        sb.append("Date & Time: ").append(chartResult.getBirthData().getBirthDateTime()).append("\n");
        sb.append("Location: ").append(chartResult.getBirthData().getLatitude()).append(", ").append(chartResult.getBirthData().getLongitude()).append("\n\n");
        
        sb.append("ASCENDANT (LAGNA)\n");
        sb.append("Rashi: ").append(chartResult.getAscendant().getRashi().getEnglishName()).append(" (").append(chartResult.getAscendant().getRashi().getSanskritName()).append(")\n");
        sb.append("Degree: ").append(String.format("%.2f", chartResult.getAscendant().getStartDegree())).append("°\n\n");
        
        sb.append("PLANETARY POSITIONS\n");
        sb.append("==================\n");
        for (ChartResult.PlanetaryPosition position : chartResult.getPlanetaryPositions()) {
            sb.append(position.getPlanet().getEnglishName()).append(": ");
            sb.append(position.getRashi().getEnglishName()).append(" ");
            sb.append(String.format("%.2f", position.getDegreeInRashi())).append("°\n");
        }
        
        return sb.toString();
    }
    
    @Override
    public DetailedChartResult generateDetailedChart(BirthData birthData) {
        ChartResult baseResult = generateBirthChart(birthData);
        
        // Generate aspects (simplified)
        AspectInfo[] aspects = generateAspects(baseResult.getPlanetaryPositions());
        
        // Generate relationships (simplified)
        RelationshipInfo[] relationships = generateRelationships(baseResult.getPlanetaryPositions());
        
        // Generate planetary strengths (simplified)
        StrengthInfo[] strengths = generatePlanetaryStrengths(baseResult.getPlanetaryPositions());
        
        return new DetailedChartResult(baseResult, aspects, relationships, strengths);
    }
    
    @Override
    public ChartResult generateDivisionalChart(BirthData birthData, VargaType vargaType) {
        // A divisional chart is pure arithmetic on the rashi longitudes: each planet is projected
        // into its varga sign, and houses are counted from the varga lagna. No new ephemeris call.
        LocalDateTime utc = toUtc(birthData);
        double lagna = SwissEphCalculator.calculateAscendant(utc, birthData.getLatitude(), birthData.getLongitude());
        Locale locale = LocaleContextHolder.getLocale();
        int vargaLagnaSign = vargaSignIndex(lagna, vargaType);

        List<ChartResult.PlanetaryPosition> positions = new ArrayList<>();
        for (PlanetSample sample : samplePlanets(utc, birthData.getLatitude(), birthData.getLongitude())) {
            positions.add(buildVargaPosition(sample, vargaLagnaSign, vargaType, locale));
        }
        ChartResult.PlanetaryPosition[] positionArray = positions.toArray(new ChartResult.PlanetaryPosition[0]);
        ChartResult.House[] houses = buildWholeSignHouses(vargaLagnaSign * 30.0, positionArray);
        return new ChartResult(birthData, positionArray, houses);
    }

    @Override
    public DashaResult generateDashaChart(BirthData birthData, DashaType dashaType) {
        LocalDateTime startDate = birthData.getBirthDateTime();
        LocalDateTime endDate = startDate.plusYears(120); // The Vimshottari cycle is 120 years

        DashaPeriod[] periods = generateDashaPeriods(dashaType, startDate, endDate, toUtc(birthData));
        
        String currentDasha = periods.length > 0 ? periods[0].getPlanet() : "Unknown";
        String currentAntardasha = periods.length > 0 ? periods[0].getPlanet() : "Unknown";
        
        return new DashaResult(currentDasha, currentAntardasha, startDate, endDate, periods);
    }
    
    // ==================== PRIVATE HELPER METHODS ====================
    
    /** One raw sidereal planet sample: longitude plus retrograde flag. */
    private record PlanetSample(Planet planet, double longitude, boolean retrograde) {
    }

    private ChartResult.PlanetaryPosition[] buildPlanetaryPositions(BirthData birthData, LocalDateTime utc,
                                                                    double lagna, boolean[] fallbackUsed) {
        Locale locale = LocaleContextHolder.getLocale();
        int lagnaSign = signIndex(lagna);
        List<ChartResult.PlanetaryPosition> positions = new ArrayList<>();
        for (PlanetSample sample : samplePlanets(birthData, utc, fallbackUsed)) {
            positions.add(buildPosition(sample, lagnaSign, locale));
        }
        return positions.toArray(new ChartResult.PlanetaryPosition[0]);
    }

    private List<PlanetSample> samplePlanets(BirthData birthData, LocalDateTime utc, boolean[] fallbackUsed) {
        List<PlanetSample> samples = new ArrayList<>();
        for (Planet planet : Planet.values()) {
            try {
                PlanetaryPosition swissPos = SwissEphCalculator.calculatePlanetPosition(
                        utc, birthData.getLatitude(), birthData.getLongitude(), planet.getEnglishName());
                samples.add(new PlanetSample(planet, swissPos.getLongitude(), swissPos.isRetrograde()));
            } catch (Exception e) {
                // Fallback to simplified calculation if Swiss Ephemeris fails
                System.err.println("Warning: Using fallback calculation for " + planet.getEnglishName() + ": " + e.getMessage());
                ChartResult.PlanetaryPosition fallback = generateFallbackPosition(planet, birthData);
                double longitude = fallback.getRashi().getStartDegree() + fallback.getDegreeInRashi();
                samples.add(new PlanetSample(planet, longitude, fallback.isRetrograde()));
                if (fallbackUsed != null) fallbackUsed[0] = true;
            }
        }
        return samples;
    }

    private List<PlanetSample> samplePlanets(LocalDateTime utc, double latitude, double longitude) {
        List<PlanetSample> samples = new ArrayList<>();
        for (Planet planet : Planet.values()) {
            PlanetaryPosition swissPos = SwissEphCalculator.calculatePlanetPosition(utc, latitude, longitude, planet.getEnglishName());
            samples.add(new PlanetSample(planet, swissPos.getLongitude(), swissPos.isRetrograde()));
        }
        return samples;
    }

    /** Build a rashi-chart planet row from a sidereal longitude, with house counted from the lagna sign. */
    private ChartResult.PlanetaryPosition buildPosition(PlanetSample sample, int lagnaSign, Locale locale) {
        double longitude = sample.longitude();
        Rashi rashi = Rashi.getRashiForDegree(longitude);
        double degreeInRashi = rashi.getDegreeInRashi(longitude);
        int houseNumber = houseNumber(signIndex(longitude), lagnaSign);
        String status = localizeStatus(determineExaltationStatus(sample.planet(), longitude), locale);
        Nakshatra.Info nak = Nakshatra.of(longitude);

        String planetName = messageSource.getMessage(sample.planet().getMessageKey(), null, sample.planet().getEnglishName(), locale);
        String rashiName = messageSource.getMessage(rashi.getMessageKey(), null, rashi.getEnglishName(), locale);

        return new ChartResult.PlanetaryPosition(
                sample.planet(), planetName, rashi, rashiName, degreeInRashi, houseNumber,
                sample.retrograde(), status, nak.name(), nak.pada(), nak.lord());
    }

    /** Build a divisional-chart planet row: same longitude, projected sign, houses from the varga lagna. */
    private ChartResult.PlanetaryPosition buildVargaPosition(PlanetSample sample, int vargaLagnaSign,
                                                              VargaType vargaType, Locale locale) {
        double longitude = sample.longitude();
        Rashi rashiD1 = Rashi.getRashiForDegree(longitude);
        double degreeInRashi = rashiD1.getDegreeInRashi(longitude);
        int vargaSign = VargaCalculator.vargaSignIndex(rashiD1, degreeInRashi, vargaType);
        Rashi vargaRashi = Rashi.values()[vargaSign];
        int houseNumber = houseNumber(vargaSign, vargaLagnaSign);

        // Exaltation is a property of the sign the planet sits in, so evaluate it in the varga sign.
        double vargaLongitude = vargaSign * 30.0 + degreeInRashi;
        String status = localizeStatus(determineExaltationStatus(sample.planet(), vargaLongitude), locale);
        Nakshatra.Info nak = Nakshatra.of(longitude);

        String planetName = messageSource.getMessage(sample.planet().getMessageKey(), null, sample.planet().getEnglishName(), locale);
        String rashiName = messageSource.getMessage(vargaRashi.getMessageKey(), null, vargaRashi.getEnglishName(), locale);

        return new ChartResult.PlanetaryPosition(
                sample.planet(), planetName, vargaRashi, rashiName, degreeInRashi, houseNumber,
                sample.retrograde(), status, nak.name(), nak.pada(), nak.lord());
    }

    /**
     * Whole-sign houses (the Parashari standard): house 1 is the lagna sign in full, house 2 the
     * next sign, and so on. Each house spans exactly one sign, so its rashi always contains its
     * planets — unlike quadrant systems such as Placidus, where a house straddles two signs.
     */
    private ChartResult.House[] buildWholeSignHouses(double lagnaLongitude, ChartResult.PlanetaryPosition[] positions) {
        Locale locale = LocaleContextHolder.getLocale();
        int lagnaSign = signIndex(lagnaLongitude);
        ChartResult.House[] houses = new ChartResult.House[12];
        for (int i = 0; i < 12; i++) {
            int sign = (lagnaSign + i) % 12;
            Rashi rashi = Rashi.values()[sign];
            String rashiName = messageSource.getMessage(rashi.getMessageKey(), null, rashi.getEnglishName(), locale);
            double startDegree = sign * 30.0;

            List<ChartResult.PlanetaryPosition> housePlanets = new ArrayList<>();
            for (ChartResult.PlanetaryPosition position : positions) {
                if (position.getHouseNumber() == i + 1) {
                    housePlanets.add(position);
                }
            }
            houses[i] = new ChartResult.House(
                    i + 1, rashi, rashiName, startDegree, startDegree + 30.0,
                    housePlanets.toArray(new ChartResult.PlanetaryPosition[0]));
        }
        return houses;
    }

    /** Sign index 0-11 (Aries = 0) for a sidereal longitude. */
    private static int signIndex(double longitude) {
        double norm = ((longitude % 360.0) + 360.0) % 360.0;
        int idx = (int) Math.floor(norm / 30.0);
        return Math.min(idx, 11);
    }

    /** Whole-sign house number: count signs from the lagna sign. */
    private static int houseNumber(int planetSign, int lagnaSign) {
        return ((planetSign - lagnaSign + 12) % 12) + 1;
    }

    private static int vargaSignIndex(double longitude, VargaType vargaType) {
        Rashi rashi = Rashi.getRashiForDegree(longitude);
        return VargaCalculator.vargaSignIndex(rashi, rashi.getDegreeInRashi(longitude), vargaType);
    }

    /** UTC instant of the birth: birthDateTime is local clock time in the birth-place timezone. */
    private static LocalDateTime toUtc(BirthData birthData) {
        return birthData.getBirthDateTime().atZone(zoneOf(birthData))
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static ZoneId zoneOf(BirthData birthData) {
        return birthData.getTimeZone() == null ? ZoneOffset.UTC : birthData.getTimeZone();
    }

    private String determineExaltationStatus(Planet planet, double longitude) {
        Rashi rashi = Rashi.getRashiForDegree(longitude);
        double degreeInRashi = longitude % 30;
        
        // Deep Exaltation/Debilitation (within 1 degree)
        if (isDeepExaltation(planet, rashi, degreeInRashi)) return "Deep Exaltation";
        if (isDeepDebilitation(planet, rashi, degreeInRashi)) return "Deep Debilitation";
        
        // Sign-based status
        if (isExaltationSign(planet, rashi)) return "Exalted Sign";
        if (isDebilitationSign(planet, rashi)) return "Debilitated Sign";
        if (isOwnSign(planet, rashi)) return "Own Sign";
        if (isMoolatrikona(planet, rashi, degreeInRashi)) return "Moolatrikona";
        
        return "Neutral"; // Default
    }
    
    private String localizeStatus(String status, Locale locale) {
        switch (status) {
            case "Deep Exaltation": return messageSource.getMessage("chart.status.deep_exaltation", null, status, locale);
            case "Deep Debilitation": return messageSource.getMessage("chart.status.deep_debilitation", null, status, locale);
            case "Exalted Sign": return messageSource.getMessage("chart.status.exalted_sign", null, status, locale);
            case "Debilitated Sign": return messageSource.getMessage("chart.status.debilitated_sign", null, status, locale);
            case "Own Sign": return messageSource.getMessage("chart.status.ownsign", null, status, locale);
            case "Moolatrikona": return messageSource.getMessage("chart.status.moolatrikona", null, status, locale);
            default: return messageSource.getMessage("chart.status.neutral", null, status, locale);
        }
    }
    
    private boolean isDeepExaltation(Planet planet, Rashi rashi, double degree) {
        switch (planet) {
            case SUN: return rashi == Rashi.MESH && Math.abs(degree - 10) <= 1;
            case MOON: return rashi == Rashi.VRISHABH && Math.abs(degree - 3) <= 1;
            case MARS: return rashi == Rashi.MAKAR && Math.abs(degree - 28) <= 1;
            case MERCURY: return rashi == Rashi.KANYA && Math.abs(degree - 15) <= 1;
            case JUPITER: return rashi == Rashi.KARK && Math.abs(degree - 5) <= 1;
            case VENUS: return rashi == Rashi.MEEN && Math.abs(degree - 27) <= 1;
            case SATURN: return rashi == Rashi.TULA && Math.abs(degree - 20) <= 1;
            default: return false;
        }
    }
    
    private boolean isDeepDebilitation(Planet planet, Rashi rashi, double degree) {
        switch (planet) {
            case SUN: return rashi == Rashi.TULA && Math.abs(degree - 10) <= 1;
            case MOON: return rashi == Rashi.VRISHCHIK && Math.abs(degree - 3) <= 1;
            case MARS: return rashi == Rashi.KARK && Math.abs(degree - 28) <= 1;
            case MERCURY: return rashi == Rashi.MEEN && Math.abs(degree - 15) <= 1;
            case JUPITER: return rashi == Rashi.MAKAR && Math.abs(degree - 5) <= 1;
            case VENUS: return rashi == Rashi.KANYA && Math.abs(degree - 27) <= 1;
            case SATURN: return rashi == Rashi.MESH && Math.abs(degree - 20) <= 1;
            default: return false;
        }
    }
    
    private boolean isExaltationSign(Planet planet, Rashi rashi) {
        switch (planet) {
            case SUN: return rashi == Rashi.MESH;
            case MOON: return rashi == Rashi.VRISHABH;
            case MARS: return rashi == Rashi.MAKAR;
            case MERCURY: return rashi == Rashi.KANYA; // Own sign too, but exalted first
            case JUPITER: return rashi == Rashi.KARK;
            case VENUS: return rashi == Rashi.MEEN;
            case SATURN: return rashi == Rashi.TULA;
            case RAHU: return rashi == Rashi.VRISHABH || rashi == Rashi.MITHUN; // Common view
            case KETU: return rashi == Rashi.VRISHCHIK || rashi == Rashi.DHANU; // Common view
            default: return false;
        }
    }
    
    private boolean isDebilitationSign(Planet planet, Rashi rashi) {
        switch (planet) {
            case SUN: return rashi == Rashi.TULA;
            case MOON: return rashi == Rashi.VRISHCHIK;
            case MARS: return rashi == Rashi.KARK;
            case MERCURY: return rashi == Rashi.MEEN;
            case JUPITER: return rashi == Rashi.MAKAR;
            case VENUS: return rashi == Rashi.KANYA;
            case SATURN: return rashi == Rashi.MESH;
            case RAHU: return rashi == Rashi.VRISHCHIK || rashi == Rashi.DHANU;
            case KETU: return rashi == Rashi.VRISHABH || rashi == Rashi.MITHUN;
            default: return false;
        }
    }
    
    private boolean isOwnSign(Planet planet, Rashi rashi) {
        switch (planet) {
            case SUN: return rashi == Rashi.SINH;
            case MOON: return rashi == Rashi.KARK;
            case MARS: return rashi == Rashi.MESH || rashi == Rashi.VRISHCHIK;
            case MERCURY: return rashi == Rashi.MITHUN || rashi == Rashi.KANYA;
            case JUPITER: return rashi == Rashi.DHANU || rashi == Rashi.MEEN;
            case VENUS: return rashi == Rashi.VRISHABH || rashi == Rashi.TULA;
            case SATURN: return rashi == Rashi.MAKAR || rashi == Rashi.KUMBH;
            default: return false;
        }
    }
    
    private boolean isMoolatrikona(Planet planet, Rashi rashi, double degree) {
        switch (planet) {
            case SUN: return rashi == Rashi.SINH && degree <= 20;
            case MOON: return rashi == Rashi.VRISHABH && degree > 3 && degree <= 30;
            case MARS: return rashi == Rashi.MESH && degree <= 12; // Approx
            case MERCURY: return rashi == Rashi.KANYA && degree > 15 && degree <= 20;
            case JUPITER: return rashi == Rashi.DHANU && degree <= 10; // Approx
            case VENUS: return rashi == Rashi.TULA && degree <= 15; // Approx
            case SATURN: return rashi == Rashi.KUMBH && degree <= 20;
            default: return false;
        }
    }
    
    private ChartResult.PlanetaryPosition generateFallbackPosition(Planet planet, BirthData birthData) {
        Locale locale = LocaleContextHolder.getLocale();
        // Fallback simplified calculation
        int dayOfYear = birthData.getBirthDateTime().getDayOfYear();
        int hour = birthData.getBirthDateTime().getHour();
        
        int rashiIndex = ((dayOfYear + hour + planet.getIndex()) % 12);
        Rashi rashi = Rashi.values()[rashiIndex];
        
        double degreeInRashi = (hour + planet.getIndex()) % 30.0;
        int houseNumber = ((rashiIndex + 1) % 12) + 1;
        boolean isRetrograde = (planet.getIndex() % 3 == 0);
        String exaltationStatus = "Neutral";
        
        String planetName = messageSource.getMessage(planet.getMessageKey(), null, planet.getEnglishName(), locale);
        String rashiName = messageSource.getMessage(rashi.getMessageKey(), null, rashi.getEnglishName(), locale);
        
        return new ChartResult.PlanetaryPosition(
            planet, planetName, rashi, rashiName, degreeInRashi, houseNumber, isRetrograde, exaltationStatus
        );
    }
    
    private ChartResult.House[] generateFallbackHouses(BirthData birthData, ChartResult.PlanetaryPosition[] planetaryPositions) {
        ChartResult.House[] houses = new ChartResult.House[12];
        Locale locale = LocaleContextHolder.getLocale();
        
        // Simplified house calculation
        int dayOfYear = birthData.getBirthDateTime().getDayOfYear();
        int hour = birthData.getBirthDateTime().getHour();
        int ascendantRashiIndex = ((dayOfYear + hour) % 12);
        
        for (int i = 0; i < 12; i++) {
            int rashiIndex = (ascendantRashiIndex + i) % 12;
            Rashi rashi = Rashi.values()[rashiIndex];
            String rashiName = messageSource.getMessage(rashi.getMessageKey(), null, rashi.getEnglishName(), locale);
            
            double startDegree = rashiIndex * 30.0;
            double endDegree = startDegree + 30.0;
            
            List<ChartResult.PlanetaryPosition> housePlanets = new ArrayList<>();
            for (ChartResult.PlanetaryPosition position : planetaryPositions) {
                if (position.getHouseNumber() == i + 1) {
                    housePlanets.add(position);
                }
            }
            
            houses[i] = new ChartResult.House(
                i + 1, rashi, rashiName, startDegree, endDegree,
                housePlanets.toArray(new ChartResult.PlanetaryPosition[0])
            );
        }
        
        return houses;
    }
    
    // Format generation methods
    private String generateJsonFormat(ChartResult chartResult) {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"birthData\": {\n");
        json.append("    \"dateTime\": \"").append(chartResult.getBirthData().getBirthDateTime()).append("\",\n");
        json.append("    \"latitude\": ").append(chartResult.getBirthData().getLatitude()).append(",\n");
        json.append("    \"longitude\": ").append(chartResult.getBirthData().getLongitude()).append(",\n");
        json.append("    \"placeName\": \"").append(chartResult.getBirthData().getPlaceName()).append("\"\n");
        json.append("  },\n");
        json.append("  \"ascendant\": \"").append(chartResult.getAscendant().getRashiName()).append("\",\n");
        json.append("  \"planets\": [\n");
        
        for (int i = 0; i < chartResult.getPlanetaryPositions().length; i++) {
            ChartResult.PlanetaryPosition pos = chartResult.getPlanetaryPositions()[i];
            json.append("    {\n");
            json.append("      \"planet\": \"").append(pos.getPlanetName()).append("\",\n");
            json.append("      \"rashi\": \"").append(pos.getRashiName()).append("\",\n");
            json.append("      \"degree\": ").append(pos.getDegreeInRashi()).append(",\n");
            json.append("      \"house\": ").append(pos.getHouseNumber()).append(",\n");
            json.append("      \"retrograde\": ").append(pos.isRetrograde()).append(",\n");
            json.append("      \"exaltation\": \"").append(pos.getExaltationStatus()).append("\"\n");
            json.append("    }");
            if (i < chartResult.getPlanetaryPositions().length - 1) json.append(",");
            json.append("\n");
        }
        
        json.append("  ]\n");
        json.append("}");
        
        return json.toString();
    }
    
    private String generateXmlFormat(ChartResult chartResult) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<birthChart>\n");
        xml.append("  <birthData>\n");
        xml.append("    <dateTime>").append(chartResult.getBirthData().getBirthDateTime()).append("</dateTime>\n");
        xml.append("    <latitude>").append(chartResult.getBirthData().getLatitude()).append("</latitude>\n");
        xml.append("    <longitude>").append(chartResult.getBirthData().getLongitude()).append("</longitude>\n");
        xml.append("    <placeName>").append(chartResult.getBirthData().getPlaceName()).append("</placeName>\n");
        xml.append("  </birthData>\n");
        xml.append("  <ascendant>").append(chartResult.getAscendant().getRashi().getEnglishName()).append("</ascendant>\n");
        xml.append("  <planets>\n");
        
        for (ChartResult.PlanetaryPosition pos : chartResult.getPlanetaryPositions()) {
            xml.append("    <planet>\n");
            xml.append("      <name>").append(pos.getPlanet().getEnglishName()).append("</name>\n");
            xml.append("      <rashi>").append(pos.getRashi().getEnglishName()).append("</rashi>\n");
            xml.append("      <degree>").append(pos.getDegreeInRashi()).append("</degree>\n");
            xml.append("      <house>").append(pos.getHouseNumber()).append("</house>\n");
            xml.append("      <retrograde>").append(pos.isRetrograde()).append("</retrograde>\n");
            xml.append("      <exaltation>").append(pos.getExaltationStatus()).append("</exaltation>\n");
            xml.append("    </planet>\n");
        }
        
        xml.append("  </planets>\n");
        xml.append("</birthChart>");
        
        return xml.toString();
    }
    
    private String generateHtmlFormat(ChartResult chartResult) {
        Locale locale = LocaleContextHolder.getLocale();
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html>\n<head>\n");
        html.append("<title>Birth Chart - ").append(chartResult.getBirthData().getPlaceName()).append("</title>\n");
        html.append("<style>\n");
        html.append("body { font-family: Arial, sans-serif; margin: 20px; }\n");
        html.append("table { border-collapse: collapse; width: 100%; }\n");
        html.append("th, td { border: 1px solid #ddd; padding: 8px; text-align: left; }\n");
        html.append("th { background-color: #f2f2f2; }\n");
        html.append("</style>\n</head>\n<body>\n");
        html.append("<h1>Birth Chart (Swiss Ephemeris)</h1>\n");
        html.append("<p><strong>Name:</strong> ").append(chartResult.getBirthData().getPlaceName()).append("</p>\n");
        html.append("<p><strong>Date & Time:</strong> ").append(chartResult.getBirthData().getBirthDateTime()).append("</p>\n");
        
        String ascendantName = messageSource.getMessage(chartResult.getAscendant().getRashi().getMessageKey(), null, chartResult.getAscendant().getRashi().getEnglishName(), locale);
        html.append("<p><strong>Ascendant:</strong> ").append(ascendantName).append("</p>\n");
        
        html.append("<h2>Planetary Positions</h2>\n");
        html.append("<table>\n");
        html.append("<tr><th>Planet</th><th>Rashi</th><th>Degree</th><th>House</th><th>Retrograde</th><th>Exaltation</th></tr>\n");
        
        for (ChartResult.PlanetaryPosition pos : chartResult.getPlanetaryPositions()) {
            String planetName = messageSource.getMessage(pos.getPlanet().getMessageKey(), null, pos.getPlanet().getEnglishName(), locale);
            String rashiName = messageSource.getMessage(pos.getRashi().getMessageKey(), null, pos.getRashi().getEnglishName(), locale);
            
            html.append("<tr>\n");
            html.append("<td>").append(planetName).append("</td>\n");
            html.append("<td>").append(rashiName).append("</td>\n");
            html.append("<td>").append(String.format("%.2f", pos.getDegreeInRashi())).append("°</td>\n");
            html.append("<td>").append(pos.getHouseNumber()).append("</td>\n");
            html.append("<td>").append(pos.isRetrograde() ? "Yes" : "No").append("</td>\n");
            html.append("<td>").append(pos.getExaltationStatus()).append("</td>\n");
            html.append("</tr>\n");
        }
        
        html.append("</table>\n</body>\n</html>");
        
        return html.toString();
    }
    
    private String generateCsvFormat(ChartResult chartResult) {
        Locale locale = LocaleContextHolder.getLocale();
        StringBuilder csv = new StringBuilder();
        csv.append("Planet,Rashi,Degree,House,Retrograde,Exaltation\n");
        
        for (ChartResult.PlanetaryPosition pos : chartResult.getPlanetaryPositions()) {
            String planetName = messageSource.getMessage(pos.getPlanet().getMessageKey(), null, pos.getPlanet().getEnglishName(), locale);
            String rashiName = messageSource.getMessage(pos.getRashi().getMessageKey(), null, pos.getRashi().getEnglishName(), locale);
            
            csv.append(planetName).append(",");
            csv.append(rashiName).append(",");
            csv.append(String.format("%.2f", pos.getDegreeInRashi())).append(",");
            csv.append(pos.getHouseNumber()).append(",");
            csv.append(pos.isRetrograde() ? "Yes" : "No").append(",");
            csv.append(pos.getExaltationStatus()).append("\n");
        }
        
        return csv.toString();
    }
    
    // Aspect and relationship methods
    private AspectInfo[] generateAspects(ChartResult.PlanetaryPosition[] positions) {
        List<AspectInfo> aspects = new ArrayList<>();
        
        for (ChartResult.PlanetaryPosition p1 : positions) {
            for (ChartResult.PlanetaryPosition p2 : positions) {
                if (p1.getPlanet() == p2.getPlanet()) continue;
                
                // Calculate house distance (1-based)
                int houseDist = (p2.getHouseNumber() - p1.getHouseNumber() + 12) % 12 + 1;
                
                boolean isAspect = false;
                String aspectType = "";
                
                // All planets aspect 7th house
                if (houseDist == 7) {
                    isAspect = true;
                    aspectType = "7th House Aspect";
                }
                
                // Special Aspects
                if (!isAspect) {
                    switch (p1.getPlanet()) {
                        case MARS:
                            if (houseDist == 4 || houseDist == 8) {
                                isAspect = true;
                                aspectType = houseDist + "th House Aspect";
                            }
                            break;
                        case JUPITER:
                            if (houseDist == 5 || houseDist == 9) {
                                isAspect = true;
                                aspectType = houseDist + "th House Aspect";
                            }
                            break;
                        case SATURN:
                            if (houseDist == 3 || houseDist == 10) {
                                isAspect = true;
                                aspectType = houseDist + "th House Aspect";
                            }
                            break;
                        case RAHU:
                        case KETU:
                            if (houseDist == 5 || houseDist == 9) {
                                isAspect = true;
                                aspectType = houseDist + "th House Aspect";
                            }
                            break;
                    }
                }
                
                if (isAspect) {
                    boolean isHarmful = p1.getPlanet().isNaturalMalefic();
                    aspects.add(new AspectInfo(
                        p1.getPlanet().getEnglishName(),
                        p2.getPlanet().getEnglishName(),
                        0.0, // Exact angle not needed for sign aspect
                        aspectType,
                        isHarmful
                    ));
                }
            }
        }
        
        return aspects.toArray(new AspectInfo[0]);
    }
    
    private RelationshipInfo[] generateRelationships(ChartResult.PlanetaryPosition[] positions) {
        List<RelationshipInfo> relationships = new ArrayList<>();
        
        for (ChartResult.PlanetaryPosition p1 : positions) {
            for (ChartResult.PlanetaryPosition p2 : positions) {
                if (p1.getPlanet() == p2.getPlanet()) continue;
                
                // 1. Natural Relationship
                String naturalRel = getNaturalRelationship(p1.getPlanet(), p2.getPlanet());
                
                // 2. Temporary Relationship (Tatkalika)
                int houseDist = (p2.getHouseNumber() - p1.getHouseNumber() + 12) % 12 + 1;
                String tempRel = (houseDist == 2 || houseDist == 3 || houseDist == 4 || 
                                  houseDist == 10 || houseDist == 11 || houseDist == 12) 
                                  ? "Friend" : "Enemy";
                
                // 3. Compound Relationship (Panchadha)
                String compoundRel = calculateCompoundRelationship(naturalRel, tempRel);
                
                relationships.add(new RelationshipInfo(
                    p1.getPlanet().getEnglishName(),
                    p2.getPlanet().getEnglishName(),
                    compoundRel,
                    "Natural: " + naturalRel + ", Temporary: " + tempRel
                ));
            }
        }
        
        return relationships.toArray(new RelationshipInfo[0]);
    }
    
    private StrengthInfo[] generatePlanetaryStrengths(ChartResult.PlanetaryPosition[] positions) {
        // Simplified strength calculation based on Exaltation/Own Sign
        List<StrengthInfo> strengths = new ArrayList<>();
        
        for (ChartResult.PlanetaryPosition pos : positions) {
            double strength = 100.0; // Base strength
            String status = pos.getExaltationStatus();
            
            if (status.contains("Exalted")) strength *= 1.5;
            else if (status.contains("Own Sign")) strength *= 1.3;
            else if (status.contains("Moolatrikona")) strength *= 1.4;
            else if (status.contains("Debilitated")) strength *= 0.5;
            
            // Retrograde planets are strong (Chestha Bala)
            if (pos.isRetrograde()) strength *= 1.2;
            
            strengths.add(new StrengthInfo(
                pos.getPlanet().getEnglishName(),
                strength,
                0.0, // Ashtakavarga placeholder
                strength > 120 ? "Strong" : (strength < 80 ? "Weak" : "Moderate")
            ));
        }
        
        return strengths.toArray(new StrengthInfo[0]);
    }
    
    private DashaPeriod[] generateDashaPeriods(DashaType dashaType, LocalDateTime startDate, LocalDateTime endDate,
                                               LocalDateTime birthUtc) {
        if (dashaType != DashaType.VIMSHOTTARI) {
            return new DashaPeriod[0]; // Only Vimshottari supported for now
        }
        
        try {
             // Moon's sidereal longitude at the birth instant starts the Vimshottari cycle
             com.example.purnima.util.SwissEphCalculator.PlanetaryPosition moon = 
                 SwissEphCalculator.calculatePlanetPosition(birthUtc, 0, 0, "Moon"); // Lat/Lon don't matter for Moon longitude
             
             double moonLongitude = moon.getLongitude();
             
             // 2. Calculate Nakshatra
             double nakshatraSpan = 13.0 + (20.0/60.0); // 13.3333...
             int nakshatraIndex = (int) (moonLongitude / nakshatraSpan);
             double elapsedInNakshatra = moonLongitude % nakshatraSpan;
             double remainingFraction = 1.0 - (elapsedInNakshatra / nakshatraSpan);
             
             // 3. Dasha Lords and Periods
             // Sequence: Ketu, Venus, Sun, Moon, Mars, Rahu, Jupiter, Saturn, Mercury
             // Nakshatra 1 (Ashwini) -> Ketu
             String[] dashaLords = {"Ketu", "Venus", "Sun", "Moon", "Mars", "Rahu", "Jupiter", "Saturn", "Mercury"};
             int[] dashaYears = {7, 20, 6, 10, 7, 18, 16, 19, 17};
             
             int startLordIndex = nakshatraIndex % 9;
             double balanceYears = dashaYears[startLordIndex] * remainingFraction;
             
             List<DashaPeriod> periods = new ArrayList<>();
             LocalDateTime currentStart = startDate;
             
             // First period (Balance)
             LocalDateTime firstEnd = currentStart.plusDays((long)(balanceYears * 365.25));
             periods.add(new DashaPeriod(dashaLords[startLordIndex], currentStart, firstEnd, (int)balanceYears));
             currentStart = firstEnd;
             
             // Subsequent periods
             int currentLordIndex = (startLordIndex + 1) % 9;
             while (currentStart.isBefore(endDate)) {
                 int years = dashaYears[currentLordIndex];
                 LocalDateTime nextEnd = currentStart.plusYears(years);
                 periods.add(new DashaPeriod(dashaLords[currentLordIndex], currentStart, nextEnd, years));
                 currentStart = nextEnd;
                 currentLordIndex = (currentLordIndex + 1) % 9;
             }
             
             return periods.toArray(new DashaPeriod[0]);
             
        } catch (Exception e) {
            e.printStackTrace();
            return new DashaPeriod[0];
        }
    }

    // Helper for Natural Relationships
    private String getNaturalRelationship(Planet p1, Planet p2) {
        // Simplified table
        // Sun
        if (p1 == Planet.SUN) {
            if (p2 == Planet.MOON || p2 == Planet.MARS || p2 == Planet.JUPITER) return "Friend";
            if (p2 == Planet.MERCURY) return "Neutral";
            return "Enemy";
        }
        // Moon
        if (p1 == Planet.MOON) {
            if (p2 == Planet.SUN || p2 == Planet.MERCURY) return "Friend";
            return "Neutral"; // No enemies
        }
        // Mars
        if (p1 == Planet.MARS) {
            if (p2 == Planet.SUN || p2 == Planet.MOON || p2 == Planet.JUPITER) return "Friend";
            if (p2 == Planet.VENUS || p2 == Planet.SATURN) return "Neutral";
            return "Enemy";
        }
        // Mercury
        if (p1 == Planet.MERCURY) {
            if (p2 == Planet.SUN || p2 == Planet.VENUS) return "Friend";
            if (p2 == Planet.MARS || p2 == Planet.JUPITER || p2 == Planet.SATURN) return "Neutral";
            return "Enemy";
        }
        // Jupiter
        if (p1 == Planet.JUPITER) {
            if (p2 == Planet.SUN || p2 == Planet.MOON || p2 == Planet.MARS) return "Friend";
            if (p2 == Planet.SATURN) return "Neutral";
            return "Enemy";
        }
        // Venus
        if (p1 == Planet.VENUS) {
            if (p2 == Planet.MERCURY || p2 == Planet.SATURN) return "Friend";
            if (p2 == Planet.MARS || p2 == Planet.JUPITER) return "Neutral";
            return "Enemy";
        }
        // Saturn
        if (p1 == Planet.SATURN) {
            if (p2 == Planet.MERCURY || p2 == Planet.VENUS) return "Friend";
            if (p2 == Planet.JUPITER) return "Neutral";
            return "Enemy";
        }
        // Rahu (treated like Saturn)
        if (p1 == Planet.RAHU) {
            if (p2 == Planet.VENUS || p2 == Planet.SATURN) return "Friend";
            if (p2 == Planet.MERCURY || p2 == Planet.JUPITER) return "Neutral";
            return "Enemy";
        }
        // Ketu (treated like Mars)
        if (p1 == Planet.KETU) {
            if (p2 == Planet.MARS || p2 == Planet.VENUS) return "Friend";
            if (p2 == Planet.MERCURY || p2 == Planet.JUPITER || p2 == Planet.SATURN) return "Neutral";
            return "Enemy";
        }
        return "Neutral";
    }
    
    private String calculateCompoundRelationship(String natural, String temporal) {
        if (natural.equals("Friend")) {
            if (temporal.equals("Friend")) return "Great Friend";
            return "Neutral";
        }
        if (natural.equals("Neutral")) {
            if (temporal.equals("Friend")) return "Friend";
            return "Enemy";
        }
        if (natural.equals("Enemy")) {
            if (temporal.equals("Friend")) return "Neutral";
            return "Great Enemy";
        }
        return "Neutral";
    }
}