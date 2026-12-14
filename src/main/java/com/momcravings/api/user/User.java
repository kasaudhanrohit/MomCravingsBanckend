package com.momcravings.api.user;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "users")
public class User {

    public enum Role { CUSTOMER, ADMIN }

    public enum Status { ACTIVE, BLOCKED }

    @Id
    private String id;
    private String fullName;
    private String email;
    private String mobile;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Enumerated(EnumType.STRING)
    private Status status;
    private String avatarUrl;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Address> addresses = new ArrayList<>();
    private Instant createdAt;

    protected User() {}

    public User(String id, String fullName, String email, String mobile, String passwordHash, Role role, Instant createdAt) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.mobile = mobile;
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = Status.ACTIVE;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobile() { return mobile; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public Status getStatus() { return status; }
    public String getAvatarUrl() { return avatarUrl; }
    public List<Address> getAddresses() { return addresses; }
    public Instant getCreatedAt() { return createdAt; }

    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    /** A blocked account can't sign in, and its existing tokens are refused (AccountService.current). */
    public void setStatus(Status status) { this.status = status; }
    /** Always replace the whole list so Hibernate detects the change to the jsonb column. */
    public void setAddresses(List<Address> addresses) { this.addresses = new ArrayList<>(addresses); }
}
