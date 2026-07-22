package com.pokedex.core.lookup;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PriceSourceRepository extends JpaRepository<PriceSource, String> {

    List<PriceSource> findAllByOrderBySortOrderAsc();
}
