package com.momcravings.api.settings;

import java.util.List;

import com.momcravings.api.common.Patterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Frontend model `BusinessSettings`; used for both GET and PUT /settings. */
public record SettingsDto(
        @NotBlank @Size(max = 120) String businessName,
        @NotNull @Size(max = 200) String tagline,
        @NotNull @Size(max = 500) String logoUrl,
        @NotBlank @Size(max = 20) String contactNumber,
        @NotBlank @Size(max = 20) String whatsappNumber,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 500) String address,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String lunchFrom,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String lunchTo,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String lunchCutoff,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String dinnerFrom,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String dinnerTo,
        @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String dinnerCutoff,
        @PositiveOrZero @Max(10_000) int deliveryCharge,
        @PositiveOrZero @Max(100_000) int freeDeliveryAbove,
        @PositiveOrZero @Max(100_000) int minimumOrderAmount,
        @NotNull @Size(max = 7) List<@NotNull Weekday> workingDays,
        @NotNull @Size(max = 20) List<@NotBlank String> pickupLocationIds) {

    public enum Weekday { MON, TUE, WED, THU, FRI, SAT, SUN }
}
