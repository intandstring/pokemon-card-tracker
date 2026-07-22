package com.pokedex;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for tests that touch the database. The container is static and never stopped,
 * so every test class in the run shares one Postgres and one Flyway migration — the
 * alternative costs ~5s per class.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgresTestBase {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /**
     * Wipes the domain tables before every test, in one statement so foreign keys
     * cannot dictate an order.
     *
     * <p>This lives in the base class rather than in each test's own setup because
     * per-class cleanup is order-dependent and fails silently until it doesn't: a
     * collection test leaving a holding behind made a catalog test's {@code deleteAll()}
     * throw on a foreign key, in a class that knows nothing about holdings.
     *
     * <p>Lookup tables are deliberately left alone — they are Flyway-seeded reference
     * data, and one test asserts that the sync appends to {@code printing_type}.
     */
    @BeforeEach
    void resetDomainTables() {
        jdbc.execute("truncate table holding, watchlist_item, card_metrics, price_snapshot, portfolio_snapshot, card_price, card, card_set restart identity cascade");
    }
}
