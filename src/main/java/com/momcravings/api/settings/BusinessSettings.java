package com.momcravings.api.settings;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Single-row table (id = 1). */
@Entity
@Table(name = "business_settings")
public class BusinessSettings {

    public static final int ID = 1;

    @Id
    private Integer id;
    private String businessName;
    private String tagline;
    private String logoUrl;
    private String contactNumber;
    private String whatsappNumber;
    private String email;
    private String address;
    private String lunchFrom;
    private String lunchTo;
    private String lunchCutoff;
    private String dinnerFrom;
    private String dinnerTo;
    private String dinnerCutoff;
    private int deliveryCharge;
    private int freeDeliveryAbove;
    private int minimumOrderAmount;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> workingDays = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> pickupLocationIds = new ArrayList<>();

    protected BusinessSettings() {}

    public String getLunchFrom() { return lunchFrom; }
    public String getLunchTo() { return lunchTo; }
    public String getLunchCutoff() { return lunchCutoff; }
    public String getDinnerFrom() { return dinnerFrom; }
    public String getDinnerTo() { return dinnerTo; }
    public String getDinnerCutoff() { return dinnerCutoff; }
    public int getDeliveryCharge() { return deliveryCharge; }
    public int getFreeDeliveryAbove() { return freeDeliveryAbove; }
    public int getMinimumOrderAmount() { return minimumOrderAmount; }
    public List<String> getWorkingDays() { return workingDays; }
    public List<String> getPickupLocationIds() { return pickupLocationIds; }
    /** Always replace the whole list so Hibernate detects the change to the jsonb column. */
    public void setPickupLocationIds(List<String> ids) { this.pickupLocationIds = new ArrayList<>(ids); }

    public SettingsDto toDto() {
        return new SettingsDto(businessName, tagline, logoUrl, contactNumber, whatsappNumber, email, address,
                lunchFrom, lunchTo, lunchCutoff, dinnerFrom, dinnerTo, dinnerCutoff,
                deliveryCharge, freeDeliveryAbove, minimumOrderAmount,
                workingDays.stream().map(SettingsDto.Weekday::valueOf).toList(), pickupLocationIds);
    }

    public void apply(SettingsDto d) {
        businessName = d.businessName().trim();
        tagline = d.tagline().trim();
        logoUrl = d.logoUrl();
        contactNumber = d.contactNumber();
        whatsappNumber = d.whatsappNumber();
        email = d.email().trim();
        address = d.address().trim();
        lunchFrom = d.lunchFrom();
        lunchTo = d.lunchTo();
        lunchCutoff = d.lunchCutoff();
        dinnerFrom = d.dinnerFrom();
        dinnerTo = d.dinnerTo();
        dinnerCutoff = d.dinnerCutoff();
        deliveryCharge = d.deliveryCharge();
        freeDeliveryAbove = d.freeDeliveryAbove();
        minimumOrderAmount = d.minimumOrderAmount();
        workingDays = new ArrayList<>(d.workingDays().stream().distinct().map(Enum::name).toList());
        pickupLocationIds = new ArrayList<>(d.pickupLocationIds().stream().distinct().toList());
    }
}
