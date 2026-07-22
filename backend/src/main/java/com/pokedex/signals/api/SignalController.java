package com.pokedex.signals.api;

import com.pokedex.signals.MetricsService;
import com.pokedex.signals.api.SignalDtos.OpportunityPageDto;
import com.pokedex.signals.api.SignalDtos.SignalWeightDto;
import com.pokedex.signals.api.SignalDtos.WatchlistItemDto;
import com.pokedex.signals.api.SignalDtos.WatchlistRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
public class SignalController {

    private final OpportunityService opportunities;
    private final WatchlistService watchlist;
    private final MetricsService metrics;

    public SignalController(OpportunityService opportunities,
                            WatchlistService watchlist,
                            MetricsService metrics) {
        this.opportunities = opportunities;
        this.watchlist = watchlist;
        this.metrics = metrics;
    }

    @GetMapping("/api/signals/opportunities")
    public OpportunityPageDto opportunities(
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) String setId,
            @RequestParam(required = false) List<String> confidence,
            @RequestParam(defaultValue = "false") boolean includeOwned,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int pageSize) {
        return opportunities.opportunities(maxPrice, minPrice, setId, confidence,
                includeOwned, page, pageSize);
    }

    /** The weights behind the score, so the board can show what it is weighting. */
    @GetMapping("/api/signals/weights")
    public List<SignalWeightDto> weights() {
        return opportunities.weights();
    }

    /**
     * Recomputes every card's metrics from the stored history. Runs nightly after the
     * snapshot; exposed so a weight change can be applied without waiting for 2am.
     */
    @PostMapping("/api/signals/recompute")
    public ResponseEntity<Map<String, Object>> recompute() {
        return ResponseEntity.accepted().body(Map.of("scored", metrics.recompute()));
    }

    @GetMapping("/api/watchlist")
    public List<WatchlistItemDto> watchlist() {
        return watchlist.list();
    }

    @PostMapping("/api/watchlist")
    @ResponseStatus(HttpStatus.CREATED)
    public WatchlistItemDto addToWatchlist(@Valid @RequestBody WatchlistRequest request) {
        return watchlist.add(request);
    }

    @DeleteMapping("/api/watchlist/{id}")
    public ResponseEntity<Void> removeFromWatchlist(@PathVariable long id) {
        watchlist.remove(id);
        return ResponseEntity.noContent().build();
    }
}
