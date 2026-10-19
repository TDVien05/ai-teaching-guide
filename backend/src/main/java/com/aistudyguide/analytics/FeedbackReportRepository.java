package com.aistudyguide.analytics;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackReportRepository extends JpaRepository<FeedbackReport, UUID> {
}
