package com.momcravings.api.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.momcravings.api.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class MailerTest {

    private static final String FROM = "MomCravings <no-reply@momcravings.in>";
    private static final String RELAY = "https://mail.momcravings.in/send";

    static AppProperties props(String host, boolean logCodes, String relayUrl, String relaySecret) {
        return new AppProperties(null, null, null, null,
                new AppProperties.Mail(host, 587, "", "", FROM, logCodes, relayUrl, relaySecret));
    }

    @Test
    void notConfiguredWithoutRelayOrSmtp() {
        Mailer mailer = new Mailer(props("", false, "", ""), RestClient.builder());
        assertThat(mailer.configured()).isFalse();
        assertThatThrownBy(() -> mailer.send("a@b.in", "Hi", "text", null)).isInstanceOf(Mailer.NotSentException.class);
    }

    @Test
    void badRelaySettingsFailAtStartup() {
        assertThatThrownBy(() -> new Mailer(props(null, false, RELAY, ""), RestClient.builder()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("MAIL_RELAY_SECRET");
        assertThatThrownBy(() -> new Mailer(props(null, false, "http://mail.momcravings.in/send", "s"), RestClient.builder()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("https://");
        // Plain http is fine for a mailer on the same machine.
        assertThat(new Mailer(props(null, false, "http://localhost:3100/send", "s"), RestClient.builder()).configured()).isTrue();
    }

    @Test
    void relaySendsTextAndOptionalHtml() {
        RestClient.Builder http = RestClient.builder();
        MockRestServiceServer relay = MockRestServiceServer.bindTo(http).build();
        relay.expect(requestTo(RELAY))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer relay-secret"))
                .andExpect(jsonPath("$.to").value("asha@example.com"))
                .andExpect(jsonPath("$.text").value("plain"))
                .andExpect(jsonPath("$.html").doesNotExist())
                .andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON).body("{\"status\":\"sent\"}"));
        relay.expect(requestTo(RELAY))
                .andExpect(jsonPath("$.html").value("<p>rich</p>"))
                .andRespond(withStatus(HttpStatus.ACCEPTED));

        // SMTP settings are ignored while the mailer is configured.
        Mailer mailer = new Mailer(props("smtp.gmail.com", false, RELAY, "relay-secret"), http);
        mailer.send("asha@example.com", "Subject", "plain", null);
        mailer.send("asha@example.com", "Subject", "plain", "<p>rich</p>");
        relay.verify();
    }

    @Test
    void relayRefusalBecomesNotSent() {
        RestClient.Builder http = RestClient.builder();
        MockRestServiceServer relay = MockRestServiceServer.bindTo(http).build();
        relay.expect(requestTo(RELAY))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"Email not sent\"}"));
        assertThatThrownBy(() -> new Mailer(props(null, false, RELAY, "relay-secret"), http).send("asha@example.com", "S", "t", null))
                .isInstanceOf(Mailer.NotSentException.class);
    }
}
