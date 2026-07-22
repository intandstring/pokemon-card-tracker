package com.pokedex.signals;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Serialises the per-component breakdown to and from the {@code components} jsonb
 * column.
 *
 * <p>Stored as JSON rather than a child table because it is a derived, read-together
 * display artefact — the UI always wants a card's whole breakdown and never queries
 * across components. A null score survives the round trip intact, which matters: "not
 * computable" must not come back as 0.
 *
 * <p>Note the split packages: Spring Boot 4 ships Jackson 3, whose databind lives under
 * {@code tools.jackson}, while the annotations remain on the 2.x
 * {@code com.fasterxml.jackson.annotation} coordinates.
 */
public final class BreakdownJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, ComponentScore>> TYPE =
            new TypeReference<>() {
            };

    private BreakdownJson() {
    }

    public static String serialise(Map<String, ComponentScore> breakdown) {
        return MAPPER.writeValueAsString(breakdown);
    }

    public static Map<String, ComponentScore> deserialise(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return MAPPER.readValue(json, TYPE);
    }
}
