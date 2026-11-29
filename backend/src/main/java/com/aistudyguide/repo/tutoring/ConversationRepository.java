package com.aistudyguide.repo.tutoring;

import com.aistudyguide.entity.tutoring.Conversation;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByStepId(UUID stepId);
}
