package com.pokedex.catalog.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "pokemontcg")
public record PokemonTcgProperties(
        String baseUrl,
        /* Optional. Absent is legal but caps the account at ~1k requests/day. */
        String apiKey,
        int pageSize,
        /* Politeness pause between pages; a full sync is ~80 requests. */
        long requestDelayMs,
        long timeoutSeconds,
        /*
         * First retry delay; each subsequent attempt doubles it. Configurable purely so
         * tests can drive the retry paths without paying 30 real seconds per failed page.
         */
        long retryBackoffMs) {

    public PokemonTcgProperties {
        if (pageSize <= 0 || pageSize > 250) {
            // 250 is the API's own ceiling.
            pageSize = 250;
        }
        if (retryBackoffMs < 0) {
            retryBackoffMs = 0;
        }
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    public Duration timeout() {
        return Duration.ofSeconds(timeoutSeconds);
    }
}
