package com.aistudyguide.repo.knowledge;

import com.aistudyguide.entity.library.LibraryPage;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface LibraryPageRepository extends JpaRepository<LibraryPage, UUID> {

    List<LibraryPage> findByDocumentIdOrderByPageNumber(UUID documentId);

    /** Removes transcriptions made with another model or prompt version. */
    @Modifying
    @Transactional
    @Query("delete from LibraryPage p where p.documentId = :documentId and (p.model <> :model or p.promptVersion <> :version)")
    void deleteOutdated(UUID documentId, String model, String version);
}
