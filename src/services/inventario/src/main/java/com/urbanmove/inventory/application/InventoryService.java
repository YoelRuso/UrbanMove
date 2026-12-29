package com.urbanmove.inventory.application;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.in.PurchaseHandler;
import com.urbanmove.inventory.application.port.in.Requester;
import com.urbanmove.inventory.application.port.in.Role;
import com.urbanmove.inventory.application.port.in.VehiclePurchased;
import com.urbanmove.inventory.application.port.out.AssetRepository;
import com.urbanmove.inventory.application.port.out.ProcessedEvents;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Casos de uso de Inventario. Java puro: las transacciones las pone {@code config} alrededor, de modo que
 * marcar el evento como tratado y dar de alta el activo se guardan juntos o no se guarda ninguno.
 */
public class InventoryService implements AssetQueries, PurchaseHandler {

    private final AssetRepository assets;
    private final ProcessedEvents processedEvents;
    private final Clock clock;

    public InventoryService(AssetRepository assets, ProcessedEvents processedEvents, Clock clock) {
        this.assets = Objects.requireNonNull(assets, "assets");
        this.processedEvents = Objects.requireNonNull(processedEvents, "processedEvents");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public PageResult<Asset> list(AssetFilter filter, PageQuery page, Requester requester) {
        requireStaff(requester, "Listing assets");
        return assets.find(filter, page);
    }

    @Override
    public Asset get(ResourceId id, Requester requester) {
        requireStaff(requester, "Reading an asset");
        return assets.findById(id).orElseThrow(() -> new AssetNotFoundException(id));
    }

    @Override
    public boolean handle(VehiclePurchased event) {
        Instant now = clock.instant();
        if (!processedEvents.markProcessed(event.eventId(), VehiclePurchased.EVENT_TYPE, now)) {
            return false;
        }
        Asset asset = Asset.purchased(event.resourceId(), event.type(), event.model(), event.purchasedAt(), now);
        if (!assets.insert(asset)) {
            throw new DuplicateAssetException(event.resourceId(), event.eventId());
        }
        return true;
    }

    private static void requireStaff(Requester requester, String operation) {
        if (!requester.hasAny(Role.MAINTENANCE, Role.ADMIN)) {
            throw new AccessDeniedException(operation + " requires role MAINTENANCE or ADMIN");
        }
    }
}
