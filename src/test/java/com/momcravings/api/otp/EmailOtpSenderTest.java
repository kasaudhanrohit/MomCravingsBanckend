package com.momcravings.api.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class EmailOtpSenderTest {

    private static AppProperties props(String host, boolean logCodes) {
        return new AppProperties(null, null, null, null,
                new AppProperties.Mail(host, 587, "", "", "MomCravings <no-reply@momcravings.in>", logCodes));
    }

    @Test
    void withoutSmtpRegistrationIsRefusedUnlessCodesAreLogged() {
        assertThatThrownBy(() -> new EmailOtpSender(props("", false)).send("a@b.in", "Asha", "123456", Duration.ofMinutes(10)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        // Local development: the code goes to the log and nothing is thrown.
        new EmailOtpSender(props(null, true)).send("a@b.in", "Asha", "123456", Duration.ofMinutes(10));
    }

    @Test
    void emailSaysTheCodeAndExpiry() {
        assertThat(EmailOtpSender.body("Asha", "042917", Duration.ofMinutes(10)))
                .startsWith("Hi Asha,")
                .contains("    042917")
                .contains("expires in 10 minutes");
    }
}
