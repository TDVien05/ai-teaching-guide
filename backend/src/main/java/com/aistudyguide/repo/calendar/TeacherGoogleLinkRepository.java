package com.aistudyguide.repo.calendar;

import com.aistudyguide.entity.calendar.TeacherGoogleLink;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeacherGoogleLinkRepository extends JpaRepository<TeacherGoogleLink, UUID> {
}
