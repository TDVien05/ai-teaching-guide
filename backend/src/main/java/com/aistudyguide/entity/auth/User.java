package com.aistudyguide.entity.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Minimal account: a display name; no real name or email required (PROJECT.md §10, §13). */
@Entity
@Table(name = "users")
public class User {

    public enum Status { ACTIVE, DISABLED }

    public enum Role { STUDENT, ADMIN, TEACHER }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(name = "display_name", nullable = false, length = 50)
    private String displayName;

    @Column(length = 254)
    private String email;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    /** Empty for admins and teachers, and for students until they finish the profile step after registering. */
    @Column
    private Integer grade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.STUDENT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.ACTIVE;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public User(String username, String displayName, String email, String passwordHash, Integer grade) {
        this.username = username;
        this.displayName = displayName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.grade = grade;
    }

    /** Admin accounts are only created by the server (see AdminSeeder), never through registration. */
    public static User admin(String username, String displayName, String passwordHash) {
        return staff(Role.ADMIN, username, displayName, passwordHash);
    }

    /** Teacher accounts are only created by the server (see TeacherSeeder), never through registration. */
    public static User teacher(String username, String displayName, String passwordHash) {
        return staff(Role.TEACHER, username, displayName, passwordHash);
    }

    private static User staff(Role role, String username, String displayName, String passwordHash) {
        User user = new User();
        user.username = username;
        user.displayName = displayName;
        user.passwordHash = passwordHash;
        user.role = role;
        return user;
    }

    public UUID getId() { return id; }
    public Role getRole() { return role; }
    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Integer getGrade() { return grade; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }

    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setGrade(Integer grade) { this.grade = grade; }
}
