package com.momcravings.api.settings;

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

    public SettingsController(SettingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public SettingsDto get() {
        return load().toDto();
    }

    @PutMapping
    @Transactional
    public SettingsDto update(@Valid @RequestBody SettingsDto request) {
        BusinessSettings settings = load();
        settings.apply(request);
        return settings.toDto();
    }

    private BusinessSettings load() {
        return repository.findById(BusinessSettings.ID).orElseThrow(() -> ApiException.notFound("Business settings"));
    }
}
