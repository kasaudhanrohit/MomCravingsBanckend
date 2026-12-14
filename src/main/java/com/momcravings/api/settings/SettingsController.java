package com.momcravings.api.settings;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.momcravings.api.common.ApiException;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final SettingsRepository repository;
    private final PickupLocationRepository pickupLocations;

    public SettingsController(SettingsRepository repository, PickupLocationRepository pickupLocations) {
        this.repository = repository;
        this.pickupLocations = pickupLocations;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public SettingsDto get() {
        return load().toDto();
    }

    @PutMapping
    @Transactional
    public SettingsDto update(@Valid @RequestBody SettingsDto request) {
        long known = pickupLocations.findAllById(request.pickupLocationIds()).size();
        if (known != request.pickupLocationIds().stream().distinct().count()) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "Validation failed", "Unknown pickup point.",
                    Map.of("pickupLocationIds", "Unknown pickup point"));
        }
        BusinessSettings settings = load();
        settings.apply(request);
        return settings.toDto();
    }

    /** Public: the pickup points customers can choose at checkout, in the order the settings list them. */
    @GetMapping("/pickup-locations")
    @Transactional(readOnly = true)
    public List<PickupLocation.Dto> pickupLocations() {
        List<String> ids = load().getPickupLocationIds();
        Map<String, PickupLocation> byId = pickupLocations.findAllById(ids).stream()
                .collect(Collectors.toMap(PickupLocation::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(PickupLocation::toDto).toList();
    }

    private BusinessSettings load() {
        return repository.findById(BusinessSettings.ID).orElseThrow(() -> ApiException.notFound("Business settings"));
    }
}
