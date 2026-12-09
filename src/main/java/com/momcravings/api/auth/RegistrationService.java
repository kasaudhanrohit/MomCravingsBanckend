package com.momcravings.api.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.momcravings.api.auth.AuthDtos.OtpChallenge;
import com.momcravings.api.auth.AuthDtos.RegisterRequest;
import com.momcravings.api.auth.AuthDtos.VerifyOtpRequest;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.otp.OtpRepository;
import com.momcravings.api.otp.OtpSender;
import com.momcravings.api.otp.OtpVerification;
import com.momcravings.api.otp.OtpVerification.Channel;
import com.momcravings.api.otp.OtpVerification.Purpose;
import com.momcravings.api.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Two-step signup: the details are kept with a one-time code sent to the customer's email, and the
 * account is created only when the right code comes back. Three wrong codes, or an expired code,
 * discard the pending signup and the customer starts again.
 */
@Service
public class RegistrationService {

    public static final int CODE_LENGTH = 6;
    public static final int MAX_ATTEMPTS = 3;
    public static final Duration CODE_TTL = Duration.ofMinutes(10);
    /** Minimum gap between two codes for the same email, so the form can't be used to flood an inbox. */
    public static final Duration RESEND_AFTER = Duration.ofSeconds(60);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountService accounts;
    private final OtpRepository otps;
    private final List<OtpSender> senders;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public RegistrationService(AccountService accounts, OtpRepository otps, List<OtpSender> senders,
                               PasswordEncoder encoder, Clock clock) {
        this.accounts = accounts;
        this.otps = otps;
        this.senders = senders;
        this.encoder = encoder;
        this.clock = clock;
    }

    /** Step 1: checks the details, stores them with a new code and emails the code. */
    @Transactional
    public OtpChallenge requestCode(RegisterRequest request) {
        String email = AccountService.normaliseEmail(request.email());
        accounts.requireAvailable(email, request.mobile());
        Instant now = clock.instant();
        otps.deleteExpired(now);

        OtpVerification previous = otps.findByPurposeAndChannelAndDestination(Purpose.REGISTRATION, Channel.EMAIL, email).orElse(null);
        if (previous != null) {
            long wait = Duration.between(now, previous.getCreatedAt().plus(RESEND_AFTER)).toSeconds();
            if (wait > 0) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait",
                        "A code was just sent to " + email + ". You can ask for a new one in " + wait + " seconds.")
                        .with("retryAfterSeconds", wait);
            }
            otps.delete(previous);
            otps.flush();
        }

        String code = newCode();
        String fullName = request.fullName().trim();
        OtpVerification pending = new OtpVerification(Ids.newId("otp-"), Purpose.REGISTRATION, Channel.EMAIL, email,
                encoder.encode(code), now, now.plus(CODE_TTL))
                .withSignup(fullName, email, request.mobile(), encoder.encode(request.password()));
        otps.save(pending);
        // Sent last: if sending fails the transaction rolls back and no pending signup is left behind.
        sender(Channel.EMAIL).send(email, fullName.split(" ")[0], code, CODE_TTL);
        return new OtpChallenge(pending.getId(), Channel.EMAIL.name(), email, pending.getExpiresAt().toEpochMilli(),
                MAX_ATTEMPTS, (int) RESEND_AFTER.toSeconds());
    }

    /**
     * Step 2: creates the account when the code matches. Wrong codes are counted even though the
     * request fails, hence noRollbackFor.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public User verify(VerifyOtpRequest request) {
        OtpVerification pending = otps.lockById(request.verificationId())
                .filter(v -> v.getPurpose() == Purpose.REGISTRATION)
                .orElseThrow(() -> restart("This verification code is no longer valid. Please fill in the form again to get a new code."));
        if (!clock.instant().isBefore(pending.getExpiresAt())) {
            otps.delete(pending);
            throw restart("Your code has expired. Please fill in the form again to get a new code.");
        }
        if (!encoder.matches(request.code(), pending.getCodeHash())) {
            pending.recordFailedAttempt();
            int left = MAX_ATTEMPTS - pending.getAttempts();
            if (left <= 0) {
                otps.delete(pending);
                throw restart("Incorrect code entered " + MAX_ATTEMPTS + " times. For your security, please fill in the form again to get a new code.");
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "Incorrect code",
                    "That code is incorrect. You have " + left + (left == 1 ? " attempt" : " attempts") + " left.",
                    Map.of("code", "Incorrect code"))
                    .with("attemptsLeft", left);
        }
        otps.delete(pending);
        // Re-checked here: the email or mobile may have been registered since the code was sent.
        return accounts.createCustomer(pending.getFullName(), pending.getEmail(), pending.getMobile(), pending.getPasswordHash());
    }

    /** 410 Gone: the pending signup is discarded; the client resets the form. */
    private static ApiException restart(String detail) {
        return new ApiException(HttpStatus.GONE, "Verification failed", detail).with("attemptsLeft", 0);
    }

    private OtpSender sender(Channel channel) {
        return senders.stream().filter(s -> s.channel() == channel).findFirst()
                .orElseThrow(() -> new IllegalStateException("No OtpSender for " + channel));
    }

    static String newCode() {
        return String.format(Locale.ROOT, "%0" + CODE_LENGTH + "d", RANDOM.nextInt((int) Math.pow(10, CODE_LENGTH)));
    }
}
