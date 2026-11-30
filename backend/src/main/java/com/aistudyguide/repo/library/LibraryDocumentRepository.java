package com.aistudyguide.repo.library;

import com.aistudyguide.entity.library.LibraryDocument;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** The library is shared by all admins, so queries are not scoped by user. Access is limited by the admin role. */
public interface LibraryDocumentRepository extends JpaRepository<LibraryDocument, UUID> {

    List<LibraryDocument> findAllByOrderByCreatedAtDesc();

    @Query("select d.storageKey from LibraryDocument d where d.storageKey in :keys")
    List<String> findExistingKeys(Collection<String> keys);

    @Query("select d from LibraryDocument d where d.status = 'PROCESSING' and d.updatedAt < :before")
    List<LibraryDocument> findProcessingNotUpdatedSince(Instant before);

    @Query("select d.id from LibraryDocument d where d.graphStatus in ('QUEUED', 'PROCESSING') order by d.createdAt")
    List<UUID> findGraphRunningIds();
}
