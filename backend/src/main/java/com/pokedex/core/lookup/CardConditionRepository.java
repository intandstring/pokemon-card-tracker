package com.pokedex.core.lookup;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardConditionRepository extends JpaRepository<CardCondition, String> {

    List<CardCondition> findAllByOrderBySortOrderAsc();

    Optional<CardCondition> findByIsDefaultTrue();
}
