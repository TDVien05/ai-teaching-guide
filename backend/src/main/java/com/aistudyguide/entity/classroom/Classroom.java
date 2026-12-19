package com.aistudyguide.entity.classroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** A class run by one teacher. Students join it with the code and the password. */
@Entity
@Table(name = "classes")
public class Classroom {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private UUID teacherId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "join_code", nullable = false, updatable = false, length = 8)
    private String joinCode;

    @Column(name = "join_password_hash", nullable = false, length = 100)
    private String joinPasswordHash;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Classroom() {
    }

    public Classroom(UUID teacherId, String name, String joinCode, String joinPasswordHash) {
        this.teacherId = teacherId;
        this.name = name;
        this.joinCode = joinCode;
        this.joinPasswordHash = joinPasswordHash;
    }

    public void rename(String name) { this.name = name; }

    public void changeJoinPasswordHash(String hash) { this.joinPasswordHash = hash; }

    public UUID getId() { return id; }
    public UUID getTeacherId() { return teacherId; }
    public String getName() { return name; }
    public String getJoinCode() { return joinCode; }
    public String getJoinPasswordHash() { return joinPasswordHash; }
    public Instant getCreatedAt() { return createdAt; }
}
