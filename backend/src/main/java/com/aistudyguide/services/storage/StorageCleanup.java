package com.aistudyguide.services.storage;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Deletes physical files AFTER the data deletion transaction commits (on rollback, files are kept).
 * If a delete fails, the orphan cleanup job handles it later.
 */
@Component
public class StorageCleanup {

    private static final Logger log = LoggerFactory.getLogger(StorageCleanup.class);

    private final StorageService storage;

    public StorageCleanup(StorageService storage) {
        this.storage = storage;
    }

    public void deleteAfterCommit(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<String> copy = List.copyOf(keys);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteNow(copy);
                }
            });
        } else {
            deleteNow(copy);
        }
    }

    public void deleteNow(Collection<String> keys) {
        if (!keys.isEmpty()) {
            log.info("Deleting stored files: count={}", keys.size());
        }
        for (String key : keys) {
            try {
                storage.delete(key);
            } catch (IOException | IllegalArgumentException e) {
                log.warn("Could not delete stored file: {}", e.getClass().getSimpleName());
            }
        }
    }
}
