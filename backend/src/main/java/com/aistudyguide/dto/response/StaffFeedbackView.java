package com.aistudyguide.dto.response;

import com.aistudyguide.entity.analytics.FeedbackReport;
import com.aistudyguide.entity.auth.User;
import java.time.Instant;

/** What an admin sees of a report: no name, username or id of the sender, only their role. */
public record StaffFeedbackView(FeedbackReport.Category category, String comment, User.Role senderRole,
                                Instant createdAt) {
}
