package com.momcravings.api.otp;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A one-time code waiting to be confirmed. Only a hash of the code is stored. */
@Entity
@Table(name = "otp_verifications")
public class OtpVerification {

    public enum Purpose { REGISTRATION }

    /** EMAIL now; SMS is planned for mobile-number OTP. */
    public enum Channel { EMAIL, SMS }

    @Id
    private String id;
    @Enumerated(EnumType.STRING)
    private Purpose purpose;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private String destination;
    private String codeHash;
    private int attempts;
    private Instant expiresAt;
    private Instant createdAt;
    // Signup details, for Purpose.REGISTRATION.
    private String fullName;
    private String email;
    private String mobile;
    private String passwordHash;

    protected OtpVerification() {}

    public OtpVerification(String id, Purpose purpose, Channel channel, String destination, String codeHash,
                           Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.purpose = purpose;
        this.channel = channel;
        this.destination = destination;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public OtpVerification withSignup(String fullName, String email, String mobile, String passwordHash) {
        this.fullName = fullName;
        this.email = email;
        this.mobile = mobile;
        this.passwordHash = passwordHash;
        return this;
    }

    public String getId() { return id; }
    public Purpose getPurpose() { return purpose; }
    public Channel getChannel() { return channel; }
    public String getDestination() { return destination; }
    public String getCodeHash() { return codeHash; }
    public int getAttempts() { return attempts; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobile() { return mobile; }
    public String getPasswordHash() { return passwordHash; }

    public void recordFailedAttempt() { attempts++; }
}
