package com.momcravings.api.mail;

import java.util.LinkedHashMap;
import java.util.Map;

import com.momcravings.api.config.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends email. Transport, in order of preference (app.mail.*):
 * <ol>
 *   <li>the MomCravings mailer (Node.js, sends through Gmail) when relay-url and relay-secret are set: it is
 *       called over HTTPS, which works where SMTP ports are blocked (Render's free tier);</li>
 *   <li>SMTP when host is set;</li>
 *   <li>otherwise nothing is configured ({@link #configured()} is false) and {@link #send} throws.</li>
 * </ol>
 * Callers decide what a failure means: a registration code must arrive, an order confirmation is best effort.
 */
@Component
public class Mailer {

    /** The email could not be handed over; the reason has been logged. */
    public static class NotSentException extends RuntimeException {
        public NotSentException(String message) {
            super(message);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final AppProperties.Mail props;
    private final RestClient relay;
    private final JavaMailSenderImpl smtp;

    public Mailer(AppProperties props, RestClient.Builder http) {
        this.props = props.mail();
        this.relay = this.props.relay() ? http.build() : null;
        this.smtp = relay == null && this.props.smtp() ? smtp(this.props) : null;
        if (relay != null) {
            log.info("Emails are sent through the mailer at {}", this.props.relayUrl());
        } else if (smtp != null) {
            log.info("Emails are sent through SMTP {}:{} from {}", this.props.host(), this.props.port(), this.props.from());
        } else {
            log.warn("No MAIL_RELAY_URL or MAIL_HOST: emails can't be sent.");
        }
    }

    public boolean configured() {
        return relay != null || smtp != null;
    }

    /**
     * Sends one email. {@code html} is optional; {@code text} is always sent as the plain-text version.
     * Throws NotSentException when nothing is configured or the transport refuses.
     */
    public void send(String to, String subject, String text, String html) {
        if (relay != null) {
            sendWithRelay(to, subject, text, html);
        } else if (smtp != null) {
            sendWithSmtp(to, subject, text, html);
        } else {
            throw new NotSentException("Email is not configured");
        }
    }

    private void sendWithRelay(String to, String subject, String text, String html) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("to", to);
        body.put("subject", subject);
        body.put("text", text);
        if (html != null) {
            body.put("html", html);
        }
        try {
            relay.post().uri(props.relayUrl().trim())
                    .headers(h -> h.setBearerAuth(props.relaySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // 401: MAIL_RELAY_SECRET differs from the mailer's. 502: Gmail refused (the mailer's log says why).
            log.error("The mailer refused \"{}\" to {}: {} {}", redact(subject), to, e.getStatusCode().value(), e.getResponseBodyAsString());
            throw new NotSentException("The mailer refused the email");
        } catch (RestClientException e) {
            log.error("Could not reach the mailer at {} to send \"{}\" to {}: {}", props.relayUrl(), redact(subject), to, e.getMessage());
            throw new NotSentException("The mailer could not be reached");
        }
    }

    private void sendWithSmtp(String to, String subject, String text, String html) {
        try {
            MimeMessage message = smtp.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, html != null, "UTF-8");
            helper.setFrom(parseFrom());
            helper.setTo(to);
            helper.setSubject(subject);
            if (html != null) {
                helper.setText(text, html);
            } else {
                helper.setText(text);
            }
            smtp.send(message);
        } catch (MessagingException | MailException e) {
            log.error("Could not send \"{}\" to {}: {}", redact(subject), to, e.getMessage());
            throw new NotSentException("SMTP refused the email");
        }
    }

    /** Subjects can carry one-time codes; never write them to the log. */
    private static String redact(String subject) {
        return subject.replaceAll("\\d{4,}", "******");
    }

    private InternetAddress parseFrom() {
        try {
            return new InternetAddress(props.from(), true);
        } catch (AddressException e) {
            throw new IllegalStateException("MAIL_FROM is not a valid address: " + props.from(), e);
        }
    }

    private static JavaMailSenderImpl smtp(AppProperties.Mail p) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(p.host());
        sender.setPort(p.port());
        sender.setUsername(p.username());
        sender.setPassword(p.password());
        sender.setDefaultEncoding("UTF-8");
        var js = sender.getJavaMailProperties();
        js.put("mail.smtp.auth", String.valueOf(p.username() != null && !p.username().isBlank()));
        js.put("mail.smtp.starttls.enable", "true");
        js.put("mail.smtp.ssl.enable", String.valueOf(p.port() == 465));
        js.put("mail.smtp.connectiontimeout", "10000");
        js.put("mail.smtp.timeout", "10000");
        js.put("mail.smtp.writetimeout", "10000");
        return sender;
    }
}
