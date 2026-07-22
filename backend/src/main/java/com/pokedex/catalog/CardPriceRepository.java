package com.pokedex.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CardPriceRepository extends JpaRepository<CardPrice, CardPriceId> {

    List<CardPrice> findByCardId(String cardId);

    /** Batched lookup so a page of search results costs one query, not one per card. */
    @Query("select p from CardPrice p where p.card.id in :cardIds")
    List<CardPrice> findByCardIdIn(@Param("cardIds") Collection<String> cardIds);
}
