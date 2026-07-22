package com.pokedex.collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HoldingRepository extends JpaRepository<Holding, Long> {

    /**
     * Every holding with its card, set, printing and condition eagerly attached.
     *
     * <p>A collection is hundreds of rows, not millions, and valuing it needs all of it
     * anyway — so one fetched query beats paging plus an N+1 storm.
     */
    @Query("""
            select h from Holding h
            join fetch h.card c
            join fetch c.set
            join fetch h.printing
            join fetch h.condition
            order by c.name asc, h.id asc
            """)
    List<Holding> findAllForValuation();

    boolean existsByCardId(String cardId);
}
