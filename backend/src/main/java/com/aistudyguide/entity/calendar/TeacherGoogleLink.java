package com.aistudyguide.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** A teacher's linked Google account. Only the encrypted refresh token is stored. */
@Entity
@Table(name = "teacher_google_links")
public class TeacherGoogleLink {

    @Id
    @Column(name = "teacher_id")
    private UUID teacherId;

    @Column(name = "refresh_token_enc", nullable = false, columnDefinition = "text")
    private String refreshTokenEnc;

    protected TeacherGoogleLink() {
    }

    public TeacherGoogleLink(UUID teacherId, String refreshTokenEnc) {
        this.teacherId = teacherId;
        this.refreshTokenEnc = refreshTokenEnc;
    }

    public UUID getTeacherId() { return teacherId; }
    public String getRefreshTokenEnc() { return refreshTokenEnc; }
}
