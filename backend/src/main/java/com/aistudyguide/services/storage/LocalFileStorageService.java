package com.aistudyguide.services.storage;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Stores files in a private directory ({@code UPLOAD_DIR}), in subdirectories named after the first 2 characters of the key.
 * Keys are validated as UUIDs before any operation, so path traversal is impossible.
 */
@Service
public class LocalFileStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);

    private static final Pattern KEY = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private final Path root;

    public LocalFileStorageService(UploadProperties properties) throws IOException {
        this.root = Path.of(properties.dir()).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    @Override
    public String store(byte[] content) throws IOException {
        String key = UUID.randomUUID().toString();
        Path target = pathFor(key);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
        try {
            Files.write(tmp, content);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        log.debug("Storage write: bytes={}", content.length);
        return key;
    }

    @Override
    public byte[] read(String storageKey) throws IOException {
        byte[] content = Files.readAllBytes(pathFor(storageKey));
        log.debug("Storage read: bytes={}", content.length);
        return content;
    }

    @Override
    public void delete(String storageKey) throws IOException {
        Files.deleteIfExists(pathFor(storageKey));
    }

    @Override
    public List<String> listKeys(Instant olderThan) throws IOException {
        List<String> keys = new ArrayList<>();
        try (Stream<Path> subdirs = Files.list(root)) {
            for (Path sub : subdirs.filter(Files::isDirectory).toList()) {
                try (Stream<Path> entries = Files.list(sub)) {
                    for (Path p : entries.filter(Files::isRegularFile).toList()) {
                        String name = p.getFileName().toString();
                        if (KEY.matcher(name).matches() && Files.getLastModifiedTime(p).toInstant().isBefore(olderThan)) {
                            keys.add(name);
                        }
                    }
                } catch (IOException ignored) {
                    // skip unreadable subdirectory (e.g. lost+found on ext4 Docker volumes)
                }
            }
        }
        return keys;
    }

    public boolean exists(String storageKey) {
        return Files.exists(pathFor(storageKey));
    }

    Path pathFor(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("invalid storage key");
        }
        Path p = root.resolve(key.substring(0, 2)).resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("invalid storage key");
        }
        return p;
    }
}
