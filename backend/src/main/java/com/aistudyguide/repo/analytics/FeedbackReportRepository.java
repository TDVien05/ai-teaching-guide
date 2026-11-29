package com.aistudyguide.repo.analytics;

import com.aistudyguide.entity.analytics.FeedbackReport;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackReportRepository extends JpaRepository<FeedbackReport, UUID> {
}
