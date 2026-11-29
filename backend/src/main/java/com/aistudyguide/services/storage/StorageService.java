package com.aistudyguide.services.storage;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Private file storage. The Compose MVP uses the file system ({@code /app/uploads}, named volume); it can later be
 * replaced with S3-compatible storage without changing callers. Keys are random UUIDs and never contain original file names.
 */
public interface StorageService {

    /** Stores the content and returns an unguessable storage key. */
    String store(byte[] content) throws IOException;

    byte[] read(String storageKey) throws IOException;

    /** Deletes the file if it exists; no error if it was already deleted. */
    void delete(String storageKey) throws IOException;

    /** Keys last modified before {@code olderThan}, used to clean up orphan files. */
    List<String> listKeys(Instant olderThan) throws IOException;
}
