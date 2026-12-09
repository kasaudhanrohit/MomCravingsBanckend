package com.momcravings.api.otp;

import java.time.Duration;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.config.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Emails codes over SMTP (app.mail.*). Without an SMTP host it logs the code when app.mail.log-codes
 * is true (local development only) and otherwise refuses with 503.
 */
@Component
public class EmailOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(EmailOtpSender.class);

    private final AppProperties.Mail props;
    private final JavaMailSenderImpl mailer;

    public EmailOtpSender(AppProperties props) {
        this.props = props.mail();
        this.mailer = this.props.configured() ? smtp(this.props) : null;
        if (mailer == null) {
            log.warn(this.props.logCodes()
                    ? "MAIL_HOST is not set: registration codes are written to this log (MAIL_LOG_CODES=true). Never use this in production."
                    : "MAIL_HOST is not set: new customers can't register until email is configured.");
        }
    }

    @Override
    public OtpVerification.Channel channel() {
        return OtpVerification.Channel.EMAIL;
    }

    @Override
    public void send(String destination, String recipientName, String code, Duration validFor) {
        if (mailer == null) {
            if (props.logCodes()) {
                log.info("Registration code for {}: {}", destination, code);
                return;
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email unavailable",
                    "We can't send verification emails right now. Please try again later or contact us.");
        }
        try {
            MimeMessage message = mailer.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(new InternetAddress(props.from()));
            helper.setTo(destination);
            helper.setSubject(code + " is your MomCravings verification code");
            helper.setText(body(recipientName, code, validFor));
            mailer.send(message);
        } catch (MessagingException | MailException e) {
            log.error("Could not send the registration code to {}: {}", destination, e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email not sent",
                    "We couldn't send the verification email. Please check the address and try again.");
        }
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
