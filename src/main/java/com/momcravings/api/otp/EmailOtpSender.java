package com.momcravings.api.otp;

import java.time.Duration;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.config.AppProperties;
import com.momcravings.api.mail.Mailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Emails one-time codes through the {@link Mailer} (MomCravings mailer or SMTP). Without either, the code is
 * logged if log-codes is true (local development only); otherwise the request gets 503.
 */
@Component
public class EmailOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(EmailOtpSender.class);

    private final Mailer mailer;
    private final boolean logCodes;

    public EmailOtpSender(Mailer mailer, AppProperties props) {
        this.mailer = mailer;
        this.logCodes = props.mail().logCodes();
        if (!mailer.configured()) {
            log.warn(logCodes
                    ? "Registration codes are written to this log (MAIL_LOG_CODES=true). Never use this in production."
                    : "New customers can't register until email is configured.");
        }
    }

    @Override
    public OtpVerification.Channel channel() {
        return OtpVerification.Channel.EMAIL;
    }

    @Override
    public void send(String destination, String recipientName, String code, Duration validFor) {
        if (!mailer.configured()) {
            if (logCodes) {
                log.info("Registration code for {}: {}", destination, code);
                return;
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email unavailable",
                    "We can't send verification emails right now. Please try again later or contact us.");
        }
        try {
            mailer.send(destination, code + " is your MomCravings verification code", body(recipientName, code, validFor), null);
        } catch (Mailer.NotSentException e) {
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
}
