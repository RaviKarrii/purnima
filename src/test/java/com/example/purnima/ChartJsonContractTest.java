package com.example.purnima;

import com.example.purnima.model.Rashi;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the JSON contract of {@link Rashi}.
 *
 * <p>Spring Boot 4 ships Jackson 3, which serialises enums through {@code toString()} by default.
 * That silently changed every {@code rashi} value in the chart endpoints from the constant name
 * ("VRISHABH") to the English name ("Taurus"), breaking clients that switch on the old values.
 * {@code Rashi.getJsonValue()} keeps the constant name in the payload; the localised name travels
 * separately in {@code rashiName}.
 */
public class ChartJsonContractTest {

    /** Mirrors the shape of a chart row, which carries both fields. */
    public static class Row {
        public Rashi rashi;
        public String rashiName;

        Row(Rashi rashi, String rashiName) {
            this.rashi = rashi;
            this.rashiName = rashiName;
        }
    }

    @Test
    public void rashiSerialisesAsEnumConstantName() {
        ObjectMapper mapper = JsonMapper.builder().build();
        String json = mapper.writeValueAsString(new Row(Rashi.VRISHABH, "Taurus"));

        assertTrue(json.contains("\"rashi\":\"VRISHABH\""),
                "rashi must stay the enum constant name, was: " + json);
        assertTrue(json.contains("\"rashiName\":\"Taurus\""),
                "the localised rashi name must stay in rashiName, was: " + json);
        assertFalse(json.contains("\"rashi\":\"Taurus\""),
                "rashi must not fall back to toString(), was: " + json);
    }
}
