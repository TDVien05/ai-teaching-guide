package com.aistudyguide.repo.llm;

import com.aistudyguide.entity.llm.LlmUsage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LlmUsageRepository extends JpaRepository<LlmUsage, UUID> {

    @Query("""
            select count(u) from LlmUsage u
            where u.userId = :userId and u.createdAt >= :since and u.task not in ('EMBEDDING', 'KNOWLEDGE')
              and u.outcome not in ('QUOTA_EXCEEDED', 'NOT_CONFIGURED')""")
    long countGenerationSince(UUID userId, Instant since);

    long countByUserIdAndTaskAndCreatedAtGreaterThanEqual(UUID userId, String task, Instant since);

    List<LlmUsage> findByAssignmentId(UUID assignmentId);
}
