package com.pokedex.core.lookup;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrintingTypeRepository extends JpaRepository<PrintingType, String> {

    List<PrintingType> findAllByOrderBySortOrderAscLabelAsc();
}
