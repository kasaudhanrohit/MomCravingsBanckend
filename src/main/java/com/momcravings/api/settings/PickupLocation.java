package com.momcravings.api.settings;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A place where customers collect PICKUP orders (frontend model `PickupLocation`). */
@Entity
@Table(name = "pickup_locations")
public class PickupLocation {

    /** mapUrl is omitted from JSON when not set. */
    public record Dto(String id, String name, String address, String timings, String mapUrl) {}

    @Id
    private String id;
    private String name;
    private String address;
    private String timings;
    private String mapUrl;

    protected PickupLocation() {}

    public String getId() { return id; }

    public Dto toDto() {
        return new Dto(id, name, address, timings, mapUrl);
    }
}
