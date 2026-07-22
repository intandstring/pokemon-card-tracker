package com.pokedex.catalog.sync;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives {@link PokemonTcgClient} against a local stub instead of the real API.
 *
 * <p>This covers the behaviour that matters most and is impossible to test against
 * pokemontcg.io itself: its 500s are intermittent, so "does a bad page abort the
 * crawl?" can only be answered deterministically with a server we control.
 */
class PokemonTcgClientTest {

    private HttpServer server;
    private PokemonTcgClient client;

    /** Pages the stub should fail, and how many requests it has served. */
    private Set<Integer> failingPages = Set.of();
    private final AtomicInteger requestCount = new AtomicInteger();

    private static final int TOTAL_CARDS = 1000;
    private static final int PAGE_SIZE = 250;

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/cards", exchange -> {
            requestCount.incrementAndGet();
            int page = pageParam(exchange.getRequestURI().getQuery());
            if (failingPages.contains(page)) {
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
                return;
            }
            byte[] body = cardPageJson(page).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();

        // Zero delays: the stub answers instantly, so the test exercises control flow
        // rather than the clock. With production backoff this class takes 3 minutes.
        var props = new PokemonTcgProperties(
                "http://127.0.0.1:" + server.getAddress().getPort(), null, PAGE_SIZE, 0, 5, 0);
        client = new PokemonTcgClient(props);
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    private static int pageParam(String query) {
        for (String part : query.split("&")) {
            if (part.startsWith("page=")) {
                return Integer.parseInt(part.substring("page=".length()));
            }
        }
        return 1;
    }

    /** One page of minimally-shaped cards with unique ids. */
    private static String cardPageJson(int page) {
        var items = new ArrayList<String>();
        int start = (page - 1) * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < TOTAL_CARDS; i++) {
            items.add("""
                    {"id":"stub-%d","name":"Card %d","set":{"id":"stub","name":"Stub Set"}}"""
                    .formatted(start + i, start + i));
        }
        return """
                {"data":[%s],"page":%d,"pageSize":%d,"count":%d,"totalCount":%d}"""
                .formatted(String.join(",", items), page, PAGE_SIZE, items.size(), TOTAL_CARDS);
    }

    private List<String> collectIds() {
        List<String> ids = new ArrayList<>();
        client.streamAllCards(payloads -> payloads.forEach(p -> ids.add(p.id())));
        return ids;
    }

    @Test
    void readsEveryPageWhenUpstreamIsHealthy() {
        List<String> ids = collectIds();

        assertThat(ids).hasSize(TOTAL_CARDS);
        assertThat(ids).startsWith("stub-0").endsWith("stub-999");
    }

    @Test
    void keepsGoingWhenOnePageIsPermanentlyBroken() {
        // The behaviour the live API forced on us: page 3 is dead, the other 750 cards
        // must still land. Aborting here would throw away a 15-minute crawl.
        failingPages = Set.of(3);

        List<String> ids = new ArrayList<>();
        var outcome = client.streamAllCards(payloads -> payloads.forEach(p -> ids.add(p.id())));

        assertThat(outcome.failedPages()).containsExactly(3);
        assertThat(ids).hasSize(750);
        assertThat(ids).doesNotContain("stub-500");
        assertThat(ids).contains("stub-0", "stub-250", "stub-750");
    }

    @Test
    void retriesATransientFailureRatherThanSkippingThePage() {
        // Fail page 2 only on its first request, then let it through.
        var attemptsAtPageTwo = new AtomicInteger();
        server.removeContext("/cards");
        server.createContext("/cards", exchange -> {
            int page = pageParam(exchange.getRequestURI().getQuery());
            if (page == 2 && attemptsAtPageTwo.incrementAndGet() == 1) {
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
                return;
            }
            byte[] body = cardPageJson(page).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });

        List<String> ids = new ArrayList<>();
        var outcome = client.streamAllCards(payloads -> payloads.forEach(p -> ids.add(p.id())));

        assertThat(outcome.failedPages()).isEmpty();
        assertThat(ids).hasSize(TOTAL_CARDS);
        assertThat(attemptsAtPageTwo.get()).isEqualTo(2);
    }

    @Test
    void givesUpQuicklyWhenTheApiIsDownFromTheFirstPage() {
        // Without a circuit breaker this is unbounded: totalCount is never learned, so
        // the loop has no idea when to stop and would grind through millions of pages.
        failingPages = Set.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);

        List<String> ids = collectIds();

        assertThat(ids).isEmpty();
        // 5 pages attempted, each retried up to 5 times.
        assertThat(requestCount.get()).isLessThanOrEqualTo(25);
    }
}
