package com.momcravings.api.common;

/** Validation patterns shared by request DTOs. */
public final class Patterns {

    /** 24h "HH:mm", e.g. "10:30". */
    public static final String TIME_OF_DAY = "^([01]\\d|2[0-3]):[0-5]\\d$";
    /** Indian 10-digit mobile number. */
    public static final String MOBILE = "^[6-9]\\d{9}$";
    public static final String PINCODE = "^[1-9]\\d{5}$";
    public static final String COUPON_CODE = "^[A-Za-z0-9_-]{3,30}$";

    private Patterns() {}
}
