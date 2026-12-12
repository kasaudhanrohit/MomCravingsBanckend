package com.momcravings.api.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.time.Duration;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class EmailOtpSenderTest {

    private static final String FROM = "MomCravings <apnaattaflourmill@gmail.com>";
    private static final String RELAY = "https://mail.momcravings.in/send";

    private static AppProperties props(String host, boolean logCodes, String relayUrl, String relaySecret) {
        return new AppProperties(null, null, null, null,
                new AppProperties.Mail(host, 587, "", "", FROM, logCodes, relayUrl, relaySecret));
    }

    @Test
    void withoutEmailRegistrationIsRefusedUnlessCodesAreLogged() {
        assertThatThrownBy(() -> new EmailOtpSender(props("", false, "", ""), RestClient.builder()).send("a@b.in", "Asha", "123456", Duration.ofMinutes(10)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.title()).isEqualTo("Email unavailable");
                });
        // Local development: the code goes to the log and nothing is thrown.
        new EmailOtpSender(props(null, true, null, null), RestClient.builder()).send("a@b.in", "Asha", "123456", Duration.ofMinutes(10));
    }

    @Test
    void badRelaySettingsFailAtStartup() {
        assertThatThrownBy(() -> new EmailOtpSender(props(null, false, RELAY, ""), RestClient.builder()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("MAIL_RELAY_SECRET");
        assertThatThrownBy(() -> new EmailOtpSender(props(null, false, "http://mail.momcravings.in/send", "s"), RestClient.builder()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("https://");
        // Plain http is fine for a mailer on the same machine.
        new EmailOtpSender(props(null, false, "http://localhost:3100/send", "s"), RestClient.builder());
    }

    @Test
    void mailerIsUsedWhenConfigured() {
        RestClient.Builder http = RestClient.builder();
        MockRestServiceServer mailer = MockRestServiceServer.bindTo(http).build();
        mailer.expect(requestTo(RELAY))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer relay-secret"))
                .andExpect(jsonPath("$.to").value("asha@example.com"))
                .andExpect(jsonPath("$.subject").value("042917 is your MomCravings verification code"))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("    042917")))
                .andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON).body("{\"status\":\"sent\"}"));

        // SMTP settings are ignored while the mailer is configured.
        new EmailOtpSender(props("smtp.gmail.com", false, RELAY, "relay-secret"), http)
                .send("asha@example.com", "Asha", "042917", Duration.ofMinutes(10));
        mailer.verify();
    }

    @Test
    void mailerRefusalBecomesEmailNotSent() {
        RestClient.Builder http = RestClient.builder();
        MockRestServiceServer mailer = MockRestServiceServer.bindTo(http).build();
        mailer.expect(requestTo(RELAY))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"Email not sent\"}"));
        assertThatThrownBy(() -> new EmailOtpSender(props(null, false, RELAY, "relay-secret"), http)
                .send("asha@example.com", "Asha", "042917", Duration.ofMinutes(10)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.title()).isEqualTo("Email not sent"));
    }

    @Test
    void emailSaysTheCodeAndExpiry() {
        assertThat(EmailOtpSender.body("Asha", "042917", Duration.ofMinutes(10)))
                .startsWith("Hi Asha,")
                .contains("    042917")
                .contains("expires in 10 minutes");
    }
}
