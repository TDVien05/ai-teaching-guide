package com.aistudyguide.entity.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Records the acknowledgement given at registration. This is a PLACEHOLDER: {@code verifiedAt} is always null because
 * there is no parent verification yet. It must not be treated as proof of legal compliance (PROJECT.md §13, §18.7).
 */
@Entity
@Table(name = "consent_records")
public class ConsentRecord {

    public static final String TYPE_GUARDIAN_AWARE = "GUARDIAN_AWARE_UNVERIFIED";
    public static final String TYPE_THIRD_PARTY_AI = "THIRD_PARTY_AI_PROCESSING_NOTICE";
    public static final String CURRENT_VERSION = "2026-10-draft";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "consent_type", nullable = false, length = 40)
    private String consentType;

    @Column(nullable = false, length = 20)
    private String version;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ConsentRecord() {
    }

    public ConsentRecord(UUID userId, String consentType, String version) {
        this.userId = userId;
        this.consentType = consentType;
        this.version = version;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getConsentType() { return consentType; }
    public String getVersion() { return version; }
    public Instant getVerifiedAt() { return verifiedAt; }
}
