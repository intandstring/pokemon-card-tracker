package com.pokedex.catalog.sync;

import com.pokedex.catalog.sync.CatalogSyncService.SyncStatus;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalog")
public class CatalogSyncController {

    private final CatalogSyncService service;

    public CatalogSyncController(CatalogSyncService service) {
        this.service = service;
    }

    /**
     * Kicks off a sync and returns 202 immediately — the crawl runs for minutes, well
     * past any reasonable HTTP timeout. Poll {@code /api/catalog/sync} for progress.
     */
    @PostMapping("/sync")
    public ResponseEntity<SyncStatus> startSync() {
        return ResponseEntity.accepted().body(service.startAsync());
    }

    @GetMapping("/sync")
    public SyncStatus status() {
        return service.status();
    }
}
