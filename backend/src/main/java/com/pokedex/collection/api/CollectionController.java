package com.pokedex.collection.api;

import com.pokedex.collection.api.CollectionDtos.CollectionViewDto;
import com.pokedex.collection.api.CollectionDtos.HoldingDto;
import com.pokedex.collection.api.CollectionDtos.HoldingRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/collection")
public class CollectionController {

    private final CollectionService service;

    public CollectionController(CollectionService service) {
        this.service = service;
    }

    /** Holdings and portfolio totals together — the page needs both, always. */
    @GetMapping
    public CollectionViewDto view() {
        return service.view();
    }

    @PostMapping("/holdings")
    @ResponseStatus(HttpStatus.CREATED)
    public HoldingDto add(@Valid @RequestBody HoldingRequest request) {
        return service.add(request);
    }

    @PutMapping("/holdings/{id}")
    public HoldingDto update(@PathVariable long id, @Valid @RequestBody HoldingRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/holdings/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
