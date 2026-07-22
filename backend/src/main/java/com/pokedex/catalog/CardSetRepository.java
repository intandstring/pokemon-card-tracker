package com.pokedex.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CardSetRepository extends JpaRepository<CardSet, String> {

    List<CardSet> findAllByOrderByReleaseDateDesc();
}
