package com.pokedex;

import org.junit.jupiter.api.Test;

// Uses the shared Testcontainers Postgres, since the context needs a database to start.
class PokemonCardTrackerApplicationTests extends PostgresTestBase {

	@Test
	void contextLoads() {
	}

}
