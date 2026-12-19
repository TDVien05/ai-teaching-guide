package com.aistudyguide.repo.tutoring;

import com.aistudyguide.entity.tutoring.Message;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findByConversationIdOrderByCreatedAtDescIdDesc(UUID conversationId, Pageable pageable);

    java.util.List<Message> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);
}
