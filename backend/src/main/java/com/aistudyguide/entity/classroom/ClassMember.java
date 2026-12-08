package com.aistudyguide.entity.classroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A student's membership of a class. Rows are inserted by ClassMemberRepository.add. */
@Entity
@Table(name = "class_members")
public class ClassMember {

    @Id
    private UUID id;

    @Column(name = "class_id", nullable = false, updatable = false)
    private UUID classId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    protected ClassMember() {
    }

    public Instant getJoinedAt() { return joinedAt; }
}
