# Purnima Vedic Astrology Library

A comprehensive Vedic Astrology library for Java that provides asthakoot (eight-fold compatibility), panchang (five elements), chart generation, dasa (planetary periods), and muhurta (auspicious timings) capabilities using **accurate Swiss Ephemeris calculations** for precise planetary positions. This library is designed to be consumed by anyone who needs precise Vedic astrology calculations in their applications.

## 🌟 Key Features

### **Accurate Astronomical Calculations**
- **Swiss Ephemeris Integration**: Uses the industry-standard Swiss Ephemeris for high-precision planetary positions.
- **Real Astronomical Data**: Calculates actual planetary positions, not approximations.
- **Accurate House Calculations**: Proper ascendant and house cusp calculations using Local Sidereal Time.
- **Retrograde Detection**: Identifies when planets are in retrograde motion.
- **Exaltation Status**: Determines planetary exaltation, debilitation, own sign, etc.
- **Julian Day Calculations**: Accurate date/time conversions for astronomical calculations.

### **Core Functionality**
- **Asthakoot Calculator**: Eight-fold compatibility analysis for marriage matching.
- **Panchang Calculator**: Five elements (Tithi, Vara, Nakshatra, Yoga, Karana) calculations with accurate end times.
- **Chart Generator**: Birth charts, compatibility charts, transit charts, and more.
- **Dasa Calculator**: Vimshottari Dasa calculations (Mahadasa, Antardasa, Pratyantardasa).
- **Muhurta Calculator**: Choghadiya, Hora, Rahu Kalam, Yamagandam, Gulika Kalam.
- **Multiple Output Formats**: Text, JSON, XML, HTML, and CSV formats.
- **Internationalization (i18n)**: Support for multiple languages.

### 🌍 Internationalization (i18n)
The library supports localized output for astrological terms (Planets, Rashis, Panchang elements).
**Supported Languages:**
*   English (`en`) - Default
*   Hindi (`hi`)
*   Telugu (`te`)
*   Sanskrit (`sa`)
*   Tamil (`ta`)
*   Kannada (`kn`)

### 📊 Asthakoot (Eight-Fold Compatibility)
- Varna Koota (Caste compatibility)
- Vashya Koota (Control compatibility)
- Tara Koota (Star compatibility)
- Yoni Koota (Sexual compatibility)
- Graha Maitri Koota (Planetary friendship)
- Gana Koota (Temperament compatibility)
- Bhakoot Koota (Rashi compatibility)
- Nadi Koota (Health compatibility)

### 📅 Panchang (Five Elements)
- **Tithi**: Lunar day calculation with end time.
- **Vara**: Weekday and ruling planet.
- **Nakshatra**: Lunar mansion with ruling planet and end time.
- **Yoga**: Solar-lunar combination with end time.
- **Karana**: Half of tithi with end time.
- **Muhurta**: Auspicious timings (Brahma, Abhijit, Godhuli, Rahu Kaal, etc.).

### 🗺️ Chart Generation
- Birth charts (Janma Kundali) with accurate planetary positions.
- Compatibility charts.
- Transit charts.
- Horoscope charts (daily, weekly, monthly, yearly).
- Divisional charts (Vargas).
- Planetary position charts.

### ⏳ Dasa (Planetary Periods)
- **Vimshottari Dasa**: 120-year cycle based on Moon's Nakshatra.
- **Mahadasa**: Major planetary periods.
- **Antardasa**: Sub-periods.
- **Pratyantardasa**: Sub-sub-periods.

### ⏰ Muhurta (Auspicious Timings)
- **Choghadiya**: Day and Night Choghadiya (Good/Bad/Neutral periods).
- **Hora**: Planetary hours.
- **Inauspicious Times**: Rahu Kalam, Yamagandam, Gulika Kalam.

## Project Structure

```
purnima/
├── pom.xml                          # Maven configuration
├── Dockerfile                       # Docker configuration
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/example/purnima/
│   │   │       ├── PurnimaAstrology.java     # Facade (Library usage)
│   │   │       ├── api/                      # Core interfaces
│   │   │       ├── model/                    # Data models
│   │   │       ├── service/                  # Implementations (Accurate & Default)
│   │   │       ├── controller/               # REST Controllers
│   │   │       └── util/                     # Utilities (SwissEph, TimeUtil)
│   │   └── resources/
│   │       ├── messages.properties           # English translations
│   │       ├── messages_hi.properties        # Hindi translations
│   │       ├── messages_te.properties        # Telugu translations
│   │       ├── messages_sa.properties        # Sanskrit translations
│   │       ├── messages_ta.properties        # Tamil translations
│   │       └── messages_kn.properties        # Kannada translations
└── README.md                        # This file
```

## Prerequisites

- Java 25 or higher (the build targets the current LTS)
- Maven 3.9 or higher

## Dependencies

The library includes the following dependencies:
- **Swiss Ephemeris (swisseph)**: For high-precision astronomical calculations. Pulled from
  JitPack and **pinned to a commit** (`6000e46cf8`) rather than `master-SNAPSHOT`, so a build is
  reproducible and the astronomical output cannot change underneath you.
- **Spring Boot 4.2.x** (Java 25, Jackson 3): For dependency injection, REST API, and i18n support.
  Library versions are managed by the Spring Boot BOM — do not pin them by hand.

That is the complete list: Jackson, SLF4J and Tomcat come in through the starters, and the
previously declared `threeten-extra` and `commons-math3` were removed because nothing imported
them (2.4 MB of dead weight in every image).

Run `mvn versions:display-dependency-updates versions:display-parent-updates` to check for newer
versions; both are wired into the normal build.
- **ThreeTen Extra**: Advanced date/time handling.
- **Jackson**: JSON processing.
- **SLF4J**: Logging framework.
- **JUnit 5**: Testing framework.

## Quick Start

### 1. Build the Project

```bash
mvn clean package
```

This creates two JAR files in the `target` directory:
- `purnima-1.0.0.jar` - Standard JAR file
- `purnima-1.0.0-jar-with-dependencies.jar` - Executable JAR with all dependencies

### 2. Docker Support

You can build and run the application using Docker.

**Build the Docker Image:**
```bash
docker build -t purnima-astrology .
```

**Run the Docker Container:**
```bash
docker run -p 8080:8080 purnima-astrology
```

### 3. API Usage (REST)

The application exposes a REST API for all astrological calculations.

#### Endpoints

#### 1. Get Panchang
Calculate Tithi, Vara, Nakshatra, Yoga, Karana.
- **Method**: `GET /api/panchang`
- **Parameters**: `date`, `latitude`, `longitude`, `placeName`, `timezone` (optional)
- **Output**: JSON with Panchang elements and end times.

**1. Get Panchang**
- **URL**: `GET /api/panchang`
- **Parameters**: `date`, `latitude`, `longitude`, `placeName`, `timezone`

**2. Get Birth Chart**
- **URL**: `GET /api/chart`
- **Parameters**: `birthTime`, `latitude`, `longitude`, `placeName`, `timezone` (optional IANA zone, e.g. `Asia/Kolkata`)
- **Example**: `GET /api/chart?birthTime=1990-05-15T14:30:00&latitude=19.076&longitude=72.877&placeName=Mumbai&timezone=Asia/Kolkata`
- `birthTime` is local clock time at the birth place; the `timezone` converts it to the UTC instant Swiss Ephemeris needs. Without a timezone the server zone (UTC) is assumed, which shifts the lagna — always send the zone for real birth data.
- Each planet carries its nakshatra, pada (1-4) and Vimshottari lord; the Moon's nakshatra is the Janma nakshatra.
- Houses are whole-sign (Parashari): house 1 is the lagna sign in full, each house spans exactly one sign.

**3. Get Vimshottari Dasa**
- **URL**: `GET /api/dasa/vimshottari`
- **Parameters**: `birthTime`, `latitude`, `longitude`, `placeName`, `zoneId`
- **Example**: `GET /api/dasa/vimshottari?birthTime=1990-05-15T14:30:00&latitude=19.076&longitude=72.877&placeName=Mumbai`

**4. Get Current Dasa**
- **URL**: `GET /api/dasa/current`
- **Parameters**: `birthTime`, `latitude`, `longitude`, `placeName`, `zoneId`

**5. Get Muhurta**
- **URL**: `GET /api/muhurta/calculate`
- **Parameters**: `date`, `latitude`, `longitude`, `zoneId`
- `GET /api/muhurta/vehicle`: Find auspicious slots for vehicle purchase.
- `GET /api/muhurta/marriage`: Find auspicious slots for marriage.
- `GET /api/muhurta/griha-pravesh`: Find auspicious slots for house warming.
- `GET /api/muhurta/business`: Find auspicious slots for starting a new business.
- `GET /api/muhurta/namakarana`: Find auspicious slots for naming ceremony.
- `GET /api/muhurta/property`: Find auspicious slots for property purchase.

**Parameters:**
- `start`: Start date-time (ISO format, e.g., `2023-01-01T00:00:00`)
- `end`: End date-time (ISO format)
- `latitude`: Latitude of the location
- `longitude`: Longitude of the location
- `zoneId`: (Optional) Timezone ID (e.g., `Asia/Kolkata`)
- **Example**: `GET /api/muhurta/calculate?date=2024-01-15&latitude=19.076&longitude=72.877`

### 4. Library Usage (Java)

You can also use the library directly in your Java code.

```java
import com.example.purnima.PurnimaAstrology;
import com.example.purnima.model.BirthData;
import com.example.purnima.model.DasaResult;
import com.example.purnima.model.MuhurtaResult;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

// Create the main astrology calculator
PurnimaAstrology astrology = new PurnimaAstrology(true);

// 1. Dasa Calculation
BirthData birthData = PurnimaAstrology.createBirthData(
    LocalDateTime.of(1990, 5, 15, 14, 30),
    19.0760, 72.8777, "Mumbai"
);
List<DasaResult> dasas = astrology.calculateVimshottariDasa(birthData);

// 2. Muhurta Calculation
MuhurtaResult muhurta = astrology.calculateMuhurta(
    LocalDate.of(2024, 1, 15),
    19.0760, 72.8777, ZoneId.of("Asia/Kolkata")
);
```

## Implementation Details

### Swiss Ephemeris
The core of the astronomical calculations is powered by the **Swiss Ephemeris** library (via the `swisseph` Java wrapper). This ensures that planetary positions are calculated with high precision (up to 0.001 arcseconds).

### Time Formatting
Panchang end times are formatted as `HH:mm` strings for better readability. The `TimeUtil` class handles the conversion from decimal hours to this format.

### Localization
The project uses Spring's `MessageSource` for internationalization.
- **Resource Bundles**: `messages_*.properties` files contain translations.
- **Dynamic Switching**: The `AccurateChartGenerator` and `DefaultPanchangCalculator` dynamically fetch translations based on the current `Locale`.

## Building Tips

- **Maven Wrapper**: Use `./mvnw` (if available) or installed `mvn` to ensure consistent build environment.
- **Skip Tests**: If you want to build quickly without running tests, use `mvn clean package -DskipTests`.
- **Docker**: Ensure Docker is running before building the image.

## Deployment & Configuration

The service is a stateless Spring Boot container: no database, no volumes, ~150 MB RSS and
0.1–0.4 s per API call. That means it runs comfortably on 512 MB of RAM and is cheap to host.

### Docker

```bash
docker build -t purnima .
docker run -p 8080:8080 purnima
# multi-arch (the JAR is pure Java, so arm64 works too)
docker buildx build --platform linux/amd64,linux/arm64 -t purnima .
```

The image runs as the unprivileged `app` user, reads `PORT` and `PURNIMA_LOG_FILE`, and honours
`JAVA_OPTS` (default: `-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError -XX:+UseSerialGC`).
Health: `GET /actuator/health` (liveness/readiness probes at `/actuator/health/liveness` and
`/actuator/health/readiness`).

### Cloud Run (recommended for a handful of users)

```bash
PROJECT=my-gcp-project ./deploy/cloudrun-deploy.sh
```

Defaults: `asia-south1` (Mumbai, Tier 1 pricing), `--min-instances 0` (scale to zero, nothing
charged while idle), `--max-instances 3` (a hard ceiling so a flood cannot run up the bill),
`512Mi` / `1 vCPU`. For 5–10 users this normally lands inside Cloud Run's monthly free tier.

Trade-off: with `min-instances 0` the first request after an idle period pays a JVM cold start
(roughly 5–8 s). Set `MIN_INSTANCES=1` to remove that, at the cost of the always-warm idle rate.

### Configuration

All settings have working defaults; every one of them is overridable by environment variable.

| Variable | Property | Default | Purpose |
|---|---|---|---|
| `PORT` | `server.port` | `8080` | HTTP port (set by most PaaS platforms) |
| `PURNIMA_CACHE_ENABLED` | `purnima.cache.enabled` | `true` | Cache panchang/muhurta results per city-day |
| `PURNIMA_CACHE_TTL_SECONDS` | `purnima.cache.ttl-seconds` | `21600` (6 h) | How long a cached city-day result is reused |
| `PURNIMA_CACHE_MAX_ENTRIES` | `purnima.cache.max-entries` | `5000` | Upper bound per cache (LRU eviction) |
| `PURNIMA_CACHE_GRID_DEGREES` | `purnima.cache.grid-degrees` | `0.1` (~11 km) | Coordinate rounding so nearby places share one entry |
| `PURNIMA_API_KEY` | `app.security.api-key` | *(empty = open API)* | When set, `/api/**` requires the key |
| `PURNIMA_API_KEY_HEADER` | `app.security.header-name` | `X-API-Key` | Header carrying the key (`Authorization: Bearer` also accepted) |
| `PURNIMA_RATE_LIMIT_ENABLED` | `app.rate-limit.enabled` | `true` | Per-client token bucket on `/api/**` |
| `PURNIMA_RATE_LIMIT_RPM` | `app.rate-limit.requests-per-minute` | `120` | Sustained requests/minute per client |
| `PURNIMA_RATE_LIMIT_BURST` | `app.rate-limit.burst` | `30` | Allowed burst per client |
| `PURNIMA_EPHE_PATH` | — (`-Dpurnima.ephe.path`) | *(empty = Moshier)* | Directory with Swiss Ephemeris `.se1` files |
| `PURNIMA_LOG_FILE` | `logging.file.name` | `logs/purnima.log` | Log file path |
| `JAVA_OPTS` | — | see Dockerfile | JVM flags |

Rate limiting is in-process, so it applies per instance; front the service with a gateway limit if
you scale beyond one instance.

### Result caching

Panchang and muhurta results are cached in-process per **city-day**. The cache key is
(day, snapped coordinates, timezone, locale) — coordinates are rounded to
`purnima.cache.grid-degrees` (default 0.1°, ~11 km) so a city and its suburbs share one entry,
and the locale is part of the key because the response names are localised. Sunrise moves by only
seconds across that bucket, well inside the resolution of a panchang or muhurta reading.

- One computation per city-day, then every subsequent request — including each day stepped over by
  the range muhurta endpoints (`/api/muhurta/marriage`, `/vehicle`, …) — is served from memory.
- Entries expire after `purnima.cache.ttl-seconds` (default 6 h) and the cache is bounded
  (`purnima.cache.max-entries`, LRU eviction). The response echoes the caller's own place name and
  exact coordinates, not the first requester's.
- `GET /api/cache/stats` reports config plus hit/miss/entry counts; `DELETE /api/cache` empties both
  caches. The cache is per instance: with multiple replicas each one warms its own.
- Tracking: `GET /api/cache/entries` lists every cached entry with creation time, last access,
  expiry and per-entry hit count. Tracing: `GET /api/cache/trace?limit=50` returns the most recent
  cache operations (HIT / MISS / COMPUTE with duration / EXPIRE / EVICT / CLEAR) newest first, and
  `GET /api/trace/requests?limit=50` returns the recent HTTP request log (method, path, query,
  status, duration — no headers or keys).
- Admin dashboard: open `/admin` in a browser for live cards (hit rates, config), the cached-entry
  table, the cache trace feed and the request log (refreshes every 5 s by default — four API reads
  per poll, chosen so the dashboard stays well inside the default 120 req/min rate limit; the
  dashboard's own reads are not recorded in the request log). If the API key is set, paste
  it into the dashboard's key field (stored in localStorage and sent as `X-API-Key`).

### Ephemeris data

The bundled Swiss Ephemeris is the pure-Java port, so the service starts with **no data files** and
uses the built-in Moshier ephemeris (slightly lower precision, no file dependency). Point
`PURNIMA_EPHE_PATH` at a directory containing the `.se1` files to use the full ephemeris; the active
mode is reported at `/actuator/info` and logged at startup.

## License

This project is open source and available under the [MIT License](LICENSE).

## Disclaimer

This library is provided for educational and research purposes. The astrological calculations are based on traditional Vedic astrology principles and use mathematical formulas for astronomical data. Users should exercise their own judgment and consult qualified astrologers for important life decisions.