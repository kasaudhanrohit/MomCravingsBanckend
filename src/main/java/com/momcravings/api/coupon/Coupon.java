package com.momcravings.api.coupon;

import java.time.LocalDate;
import java.util.Locale;

import com.momcravings.api.common.Patterns;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "coupons")
public class Coupon {

    public enum DiscountType { PERCENT, FLAT }

    /** Frontend Coupon. maxDiscount is omitted from JSON when there is no cap. */
    public record Dto(String id, String code, String description, DiscountType discountType, int value,
                      Integer maxDiscount, int minOrderValue, LocalDate expiryDate, boolean active) {}

    /** CouponUpsertRequest = Coupon without id. For PERCENT, value is 1-100. */
    public record Request(
            @NotBlank @Pattern(regexp = Patterns.COUPON_CODE, message = "3-30 letters, digits, - or _") String code,
            @NotNull @Size(max = 300) String description,
            @NotNull DiscountType discountType,
            @Positive @Max(100_000) int value,
            @Positive @Max(100_000) Integer maxDiscount,
            @PositiveOrZero @Max(100_000) int minOrderValue,
            @NotNull LocalDate expiryDate,
            boolean active) {}

    @Id
    private String id;
    private String code;
    private String description;
    @Enumerated(EnumType.STRING)
    private DiscountType discountType;
    private int value;
    private Integer maxDiscount;
    private int minOrderValue;
    private LocalDate expiryDate;
    private boolean active;

    protected Coupon() {}

    public Coupon(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public String getCode() { return code; }
    public DiscountType getDiscountType() { return discountType; }
    public int getValue() { return value; }
    public Integer getMaxDiscount() { return maxDiscount; }
    public int getMinOrderValue() { return minOrderValue; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public boolean isActive() { return active; }

    public static String normaliseCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    public void apply(Request r) {
        this.code = normaliseCode(r.code());
        this.description = r.description().trim();
        this.discountType = r.discountType();
        this.value = r.value();
        this.maxDiscount = r.maxDiscount();
        this.minOrderValue = r.minOrderValue();
        this.expiryDate = r.expiryDate();
        this.active = r.active();
    }

    public Dto toDto() {
        return new Dto(id, code, description, discountType, value, maxDiscount, minOrderValue, expiryDate, active);
    }
}
