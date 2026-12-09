package com.momcravings.api.coupon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Port of the frontend's evaluateCoupon() (core/utils/pricing.ts), with the same messages. */
public final class CouponRules {

    /** Frontend CouponValidationResult. */
    public record Result(boolean valid, String message, int discount, Coupon.Dto coupon) {}

    private CouponRules() {}

    public static Result evaluate(Coupon coupon, int subtotal, LocalDate today) {
        if (coupon == null) {
            return new Result(false, "This coupon code is not valid.", 0, null);
        }
        Coupon.Dto dto = coupon.toDto();
        if (!coupon.isActive()) {
            return new Result(false, "This coupon is no longer active.", 0, dto);
        }
        if (coupon.getExpiryDate().isBefore(today)) {
            return new Result(false, "This coupon has expired.", 0, dto);
        }
        if (subtotal < coupon.getMinOrderValue()) {
            return new Result(false, "Add items worth " + inr(coupon.getMinOrderValue() - subtotal) + " more to use "
                    + coupon.getCode() + " (min. order " + inr(coupon.getMinOrderValue()) + ").", 0, dto);
        }
        int discount = coupon.getDiscountType() == Coupon.DiscountType.FLAT
                ? coupon.getValue()
                // Math.round() in JS rounds halves up, like HALF_UP for positive amounts.
                : BigDecimal.valueOf((long) subtotal * coupon.getValue()).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValue();
        if (coupon.getMaxDiscount() != null) {
            discount = Math.min(discount, coupon.getMaxDiscount());
        }
        discount = Math.min(discount, subtotal);
        return new Result(true, coupon.getCode() + " applied — you save " + inr(discount) + "!", discount, dto);
    }

    /** Indian digit grouping, like toLocaleString('en-IN'): 150000 becomes "₹1,50,000". */
    public static String inr(int amount) {
        String digits = Integer.toString(Math.abs(amount));
        StringBuilder out = new StringBuilder();
        int len = digits.length();
        if (len <= 3) {
            out.append(digits);
        } else {
            String head = digits.substring(0, len - 3);
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) {
                    out.append(',');
                }
                out.append(head.charAt(i));
            }
            out.append(',').append(digits, len - 3, len);
        }
        return (amount < 0 ? "-₹" : "₹") + out;
    }
}
