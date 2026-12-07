package com.momcravings.api.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.momcravings.api.common.Patterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A delivery address. Used as the request body, the response and the stored jsonb element. */
public record Address(
        String id,
        @NotBlank @Size(max = 40) String label,
        @NotBlank @Size(max = 200) String line1,
        @Size(max = 200) String line2,
        @NotBlank @Size(max = 80) String city,
        @NotBlank @Size(max = 80) String state,
        @NotBlank @Pattern(regexp = Patterns.PINCODE, message = "must be a 6-digit pincode") String pincode,
        @Size(max = 200) String landmark,
        // Without the explicit name Jackson could expose the accessor isDefault() as "default".
        @JsonProperty("isDefault") boolean isDefault) {

    public Address withId(String newId) {
        return new Address(newId, label, line1, line2, city, state, pincode, landmark, isDefault);
    }

    public Address withDefault(boolean value) {
        return new Address(id, label, line1, line2, city, state, pincode, landmark, value);
    }
}
