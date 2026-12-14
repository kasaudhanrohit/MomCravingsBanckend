package com.momcravings.api.delivery;

import com.momcravings.api.common.Patterns;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A rider the kitchen assigns to delivery orders (frontend model `DeliveryPerson`). */
@Entity
@Table(name = "delivery_persons")
public class DeliveryPerson {

    public record Dto(String id, String name, String mobile, String vehicle, boolean active) {}

    /** Frontend DeliveryPersonUpsertRequest. */
    public record Request(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Pattern(regexp = Patterns.MOBILE, message = "must be a valid 10-digit mobile number") String mobile,
            @Size(max = 60) String vehicle,
            boolean active) {}

    @Id
    private String id;
    private String name;
    private String mobile;
    private String vehicle;
    private boolean active;

    protected DeliveryPerson() {}

    public DeliveryPerson(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public boolean isActive() { return active; }

    public void apply(Request r) {
        name = r.name().trim();
        mobile = r.mobile();
        vehicle = r.vehicle() == null ? "" : r.vehicle().trim();
        active = r.active();
    }

    public Dto toDto() {
        return new Dto(id, name, mobile, vehicle, active);
    }
}
