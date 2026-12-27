package com.dhandhawala.persistence;

import com.dhandhawala.auth.StaffRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One login account. Password fields are nullable because Google and
 * OTP-only users never set a password. Only the salted PBKDF2 hash is
 * stored, never the password itself.
 */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    private String passwordSalt;

    private String passwordHash;

    @Column(nullable = false)
    private String shopSlug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StaffRole role;

    @Column(nullable = false)
    private boolean emailVerified;

    /** PASSWORD, GOOGLE or OTP - how this account first signed up. */
    @Column(nullable = false, length = 16)
    private String authProvider;

    /** Google's stable subject id, set when the user links Google. */
    @Column(unique = true)
    private String googleSub;

    @Column(nullable = false)
    private Instant createdAt;

    protected UserEntity() {
    }

    public UserEntity(UUID id, String email, String passwordSalt, String passwordHash,
                      String shopSlug, StaffRole role, boolean emailVerified,
                      String authProvider, String googleSub, Instant createdAt) {
        this.id = id;
        this.email = email;
        this.passwordSalt = passwordSalt;
        this.passwordHash = passwordHash;
        this.shopSlug = shopSlug;
        this.role = role;
        this.emailVerified = emailVerified;
        this.authProvider = authProvider;
        this.googleSub = googleSub;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordSalt() {
        return passwordSalt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getShopSlug() {
        return shopSlug;
    }

    public StaffRole getRole() {
        return role;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public void setGoogleSub(String googleSub) {
        this.googleSub = googleSub;
    }
}
