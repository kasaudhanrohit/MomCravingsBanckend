package com.momcravings.api.settings;

import java.util.ArrayList;
import java.util.List;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.order.OrderRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin: every pickup point. Which ones customers can choose is set by pickupLocationIds in the business
 * settings; the public list is GET /settings/pickup-locations.
 */
@RestController
@RequestMapping("/api/v1/admin/pickup-locations")
@Transactional
public class PickupLocationController {

    private final PickupLocationRepository locations;
    private final SettingsRepository settings;
    private final OrderRepository orders;

    public PickupLocationController(PickupLocationRepository locations, SettingsRepository settings, OrderRepository orders) {
        this.locations = locations;
        this.settings = settings;
        this.orders = orders;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<PickupLocation.Dto> list() {
        return locations.findAll(Sort.by("name")).stream().map(PickupLocation::toDto).toList();
    }

    /** A new point isn't offered to customers until it is added in the settings. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PickupLocation.Dto create(@Valid @RequestBody PickupLocation.Request request) {
        PickupLocation location = new PickupLocation(Ids.newId("pl-"));
        location.apply(request);
        return locations.save(location).toDto();
    }

    @PutMapping("/{id}")
    public PickupLocation.Dto update(@PathVariable String id, @Valid @RequestBody PickupLocation.Request request) {
        PickupLocation location = locations.findById(id).orElseThrow(() -> ApiException.notFound("Pickup point"));
        location.apply(request);
        return location.toDto();
    }

    /** Refused once orders have used the point (they keep pointing at it); stop offering it in the settings instead. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        PickupLocation location = locations.findById(id).orElseThrow(() -> ApiException.notFound("Pickup point"));
        long used = orders.countByPickupLocationId(id);
        if (used > 0) {
            throw ApiException.conflict("Pickup point in use", "This pickup point has " + used
                    + " order(s). Untick it under Business settings to stop offering it instead.", null, null);
        }
        settings.findById(BusinessSettings.ID).ifPresent(s -> {
            if (s.getPickupLocationIds().contains(id)) {
                List<String> ids = new ArrayList<>(s.getPickupLocationIds());
                ids.remove(id);
                s.setPickupLocationIds(ids);
            }
        });
        locations.delete(location);
    }
}
