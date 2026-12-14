package com.momcravings.api.settings;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A place where customers collect PICKUP orders (frontend model `PickupLocation`). */
@Entity
@Table(name = "pickup_locations")
public class PickupLocation {

    /** mapUrl is omitted from JSON when not set. */
    public record Dto(String id, String name, String address, String timings, String mapUrl) {}

    /** Frontend PickupLocationUpsertRequest. */
    public record Request(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 500) String address,
            @NotBlank @Size(max = 200) String timings,
            @Size(max = 500) @Pattern(regexp = "^(https://.*)?$", message = "must start with https://") String mapUrl) {}

    @Id
    private String id;
    private String name;
    private String address;
    private String timings;
    private String mapUrl;

    protected PickupLocation() {}

    public PickupLocation(String id) {
        this.id = id;
    }

    public String getId() { return id; }

    public void apply(Request r) {
        name = r.name().trim();
        address = r.address().trim();
        timings = r.timings().trim();
        mapUrl = r.mapUrl() == null || r.mapUrl().isBlank() ? null : r.mapUrl().trim();
    }

    public Dto toDto() {
        return new Dto(id, name, address, timings, mapUrl);
    }
}
