package com.urbanmove.acquisitions.application.port.out;

import com.urbanmove.acquisitions.application.port.in.PageQuery;
import com.urbanmove.acquisitions.application.port.in.PageResult;
import com.urbanmove.acquisitions.domain.Acquisition;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: dónde se guardan las compras. */
public interface AcquisitionRepository {

    void insert(Acquisition acquisition);

    Optional<Acquisition> findById(UUID id);

    PageResult<Acquisition> find(PageQuery page);
}
