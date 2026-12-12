package com.momcravings.api.otp;

import java.time.Duration;
import java.util.Map;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.config.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Emails one-time codes. Transport, in order of preference (app.mail.*):
 * <ol>
 *   <li>the MomCravings mailer (Node.js, sends through Gmail) when relay-url and relay-secret are set: it is
 *       called over HTTPS, which works where SMTP ports are blocked (Render's free tier);</li>
 *   <li>SMTP when host is set;</li>
 *   <li>otherwise the code is logged if log-codes is true (local development only), or the request gets 503.</li>
 * </ol>
 */
@Component
public class EmailOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(EmailOtpSender.class);

    private final AppProperties.Mail props;
    private final RestClient relay;
    private final JavaMailSenderImpl smtp;

    public EmailOtpSender(AppProperties props, RestClient.Builder http) {
        this.props = props.mail();
        this.relay = this.props.relay() ? http.build() : null;
        this.smtp = relay == null && this.props.smtp() ? smtp(this.props) : null;
        if (relay != null) {
            log.info("Registration codes are emailed through the mailer at {}", this.props.relayUrl());
        } else if (smtp != null) {
            log.info("Registration codes are emailed through SMTP {}:{} from {}", this.props.host(), this.props.port(), this.props.from());
        } else {
            log.warn(this.props.logCodes()
                    ? "No MAIL_RELAY_URL or MAIL_HOST: registration codes are written to this log (MAIL_LOG_CODES=true). Never use this in production."
                    : "No MAIL_RELAY_URL or MAIL_HOST: new customers can't register until email is configured.");
        }
    }

    @Override
    public OtpVerification.Channel channel() {
        return OtpVerification.Channel.EMAIL;
    }

    @Override
    public void send(String destination, String recipientName, String code, Duration validFor) {
        String subject = code + " is your MomCravings verification code";
        String text = body(recipientName, code, validFor);
        if (relay != null) {
            sendWithRelay(destination, subject, text);
        } else if (smtp != null) {
            sendWithSmtp(destination, subject, text);
        } else if (props.logCodes()) {
            log.info("Registration code for {}: {}", destination, code);
        } else {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email unavailable",
                    "We can't send verification emails right now. Please try again later or contact us.");
        }
    }

    private void sendWithRelay(String to, String subject, String text) {
        try {
            relay.post().uri(props.relayUrl().trim())
                    .headers(h -> h.setBearerAuth(props.relaySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(Map.of("to", to, "subject", subject, "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // 401: MAIL_RELAY_SECRET differs from the mailer's. 502: Gmail refused (the mailer's log says why).
            log.error("The mailer refused the registration code to {}: {} {}", to, e.getStatusCode().value(), e.getResponseBodyAsString());
            throw notSent();
        } catch (RestClientException e) {
            log.error("Could not reach the mailer at {} to send the registration code to {}: {}", props.relayUrl(), to, e.getMessage());
            throw notSent();
        }
    }

    private void sendWithSmtp(String to, String subject, String text) {
        try {
            MimeMessage message = smtp.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(parseFrom());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            smtp.send(message);
        } catch (MessagingException | MailException e) {
            log.error("Could not send the registration code to {}: {}", to, e.getMessage());
            throw notSent();
        }
    }

    private InternetAddress parseFrom() {
        try {
            return new InternetAddress(props.from(), true);
        } catch (AddressException e) {
            throw new IllegalStateException("MAIL_FROM is not a valid address: " + props.from(), e);
        }
    }

    private static ApiException notSent() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email not sent",
                "We couldn't send the verification email. Please check the address and try again.");
    }

    static String body(String name, String code, Duration validFor) {
        return "Hi " + name + ",\n\n"
                + "Your MomCravings verification code is:\n\n"
                + "    " + code + "\n\n"
                + "It expires in " + validFor.toMinutes() + " minutes. Enter it on the registration page to create your account.\n\n"
                + "If you didn't try to sign up, you can ignore this email.\n\n"
                + "Made with Mom's Love,\nMomCravings";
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
