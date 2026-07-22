package com.pokedex.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CardRepository extends JpaRepository<Card, String> {

    /**
     * Name/set search. Both filters are optional, signalled by an empty string rather
     * than null: Postgres cannot infer a type for a bare null bind parameter, and
     * {@code lower(:name)} with null bound fails outright with
     * "function lower(bytea) does not exist". The empty-string sentinel keeps every
     * parameter unambiguously text.
     *
     * <p>{@code namePattern} arrives already lowercased and %-wrapped from
     * {@link com.pokedex.catalog.api.CardService} so no function wraps the parameter
     * here at all.
     *
     * <p>{@code join fetch} on the set avoids an N+1 when results are mapped to DTOs.
     */
    @Query("""
            select c from Card c
            join fetch c.set s
            where (:namePattern = '' or lower(c.name) like :namePattern)
              and (:setId = '' or s.id = :setId)
            """)
    Page<Card> search(@Param("namePattern") String namePattern,
                      @Param("setId") String setId,
                      Pageable pageable);

    @Query("select c from Card c join fetch c.set where c.id = :id")
    Optional<Card> findByIdWithSet(@Param("id") String id);
}
