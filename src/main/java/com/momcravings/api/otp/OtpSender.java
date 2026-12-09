package com.momcravings.api.otp;

import java.time.Duration;

/** Delivers a one-time code over one channel. Add an SMS implementation for mobile OTP. */
public interface OtpSender {

    OtpVerification.Channel channel();

    /**
     * Sends the code. Throws an ApiException (503) when the channel isn't set up, so the pending
     * verification is rolled back and the customer sees a clear message.
     */
    void send(String destination, String recipientName, String code, Duration validFor);
}
