package com.momcravings.api.contact;

import java.time.Instant;

import com.momcravings.api.common.Patterns;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "contact_messages")
public class ContactMessage {

    public enum Subject { GENERAL, BULK_ORDER, SUBSCRIPTION, FEEDBACK }

    /** Frontend ContactMessage. */
    public record Request(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = Patterns.MOBILE, message = "must be a valid 10-digit mobile number") String mobile,
            @NotNull Subject subject,
            @NotBlank @Size(min = 10, max = 2000) String message) {}

    public record Dto(String id, String reference, String name, String email, String mobile, Subject subject,
                      String message, Instant createdAt) {}

    @Id
    private String id;
    private String reference;
    private String name;
    private String email;
    private String mobile;
    @Enumerated(EnumType.STRING)
    private Subject subject;
    private String message;
    private Instant createdAt;

    protected ContactMessage() {}

    public ContactMessage(String id, String reference, Request r, Instant createdAt) {
        this.id = id;
        this.reference = reference;
        this.name = r.name().trim();
        this.email = r.email().trim().toLowerCase(java.util.Locale.ROOT);
        this.mobile = r.mobile();
        this.subject = r.subject();
        this.message = r.message().trim();
        this.createdAt = createdAt;
    }

    public String getReference() { return reference; }

    public Dto toDto() {
        return new Dto(id, reference, name, email, mobile, subject, message, createdAt);
    }
}
