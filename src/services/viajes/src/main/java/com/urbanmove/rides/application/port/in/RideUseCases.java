package com.urbanmove.rides.application.port.in;

import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.ZoneId;

import java.util.Optional;

/** Puerto de entrada: lo que se puede hacer con un viaje (src/contracts/api/viajes.openapi.yaml). */
public interface RideUseCases {

    Ride start(StartRideCommand command);

    Ride finish(RideId id, ZoneId destination, Requester requester);

    Ride get(RideId id, Requester requester);

    PageResult<Ride> list(Optional<RideStatus> status, PageQuery page, Requester requester);
}
