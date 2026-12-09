package com.momcravings.api.settings;

import java.util.List;

import com.momcravings.api.settings.SettingsDto.Weekday;

/** Business settings for unit tests, equal to the seeded row (V2__seed_catalogue.sql). */
public final class SettingsFixture {

    private SettingsFixture() {}

    public static BusinessSettings standard() {
        BusinessSettings s = new BusinessSettings() {};
        s.apply(new SettingsDto("MomCravings", "", "", "1", "1", "a@b.in", "Noida",
                "12:00", "14:30", "10:30", "19:30", "22:00", "17:30", 30, 299, 99,
                List.of(Weekday.MON, Weekday.TUE, Weekday.WED, Weekday.THU, Weekday.FRI, Weekday.SAT),
                List.of("pl-sector-63", "pl-sector-62")));
        return s;
    }
}
