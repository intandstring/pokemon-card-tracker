package com.pokedex;

import com.pokedex.catalog.sync.PokemonTcgProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(PokemonTcgProperties.class)
public class PokemonCardTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PokemonCardTrackerApplication.class, args);
    }
}
