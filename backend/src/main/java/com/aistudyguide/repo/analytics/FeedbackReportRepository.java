package com.aistudyguide.repo.analytics;

import com.aistudyguide.entity.analytics.FeedbackReport;
import com.aistudyguide.dto.response.StaffFeedbackView;
import com.aistudyguide.entity.auth.User;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FeedbackReportRepository extends JpaRepository<FeedbackReport, UUID> {

    /** Newest first. Only the sender's role is exposed, never who they are. */
    @Query("""
            select new com.aistudyguide.dto.response.StaffFeedbackView(f.category, f.comment, u.role, f.createdAt)
            from FeedbackReport f, User u where u.id = f.userId and u.role = :role order by f.createdAt desc
            """)
    List<StaffFeedbackView> findFromRole(User.Role role, Pageable page);
}
