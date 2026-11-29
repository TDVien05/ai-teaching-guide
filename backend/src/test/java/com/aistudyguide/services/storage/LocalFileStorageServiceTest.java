package com.aistudyguide.services.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageServiceTest {

    @TempDir
    Path dir;

    @Test
    void storesReadsListsAndDeletesByRandomKey() throws Exception {
        LocalFileStorageService storage = new LocalFileStorageService(new UploadProperties(dir.toString(), 10, 10, 7, 5));
        String key = storage.store(new byte[]{1, 2, 3});
        assertThat(key).matches("[0-9a-f-]{36}");
        assertThat(storage.read(key)).containsExactly(1, 2, 3);
        assertThat(storage.listKeys(Instant.now().plusSeconds(5))).containsExactly(key);
        assertThat(storage.listKeys(Instant.now().minusSeconds(3600))).isEmpty();
        storage.delete(key);
        storage.delete(key); // idempotent
        assertThat(storage.exists(key)).isFalse();
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void listKeysSkipsUnreadableSubdirectories() throws Exception {
        LocalFileStorageService storage = new LocalFileStorageService(new UploadProperties(dir.toString(), 10, 10, 7, 5));
        String key = storage.store(new byte[]{1, 2, 3});

        Path lostFound = dir.resolve("lost+found");
        Files.createDirectory(lostFound);
        lostFound.toFile().setReadable(false, false);
        lostFound.toFile().setExecutable(false, false);
        try {
            assertThat(storage.listKeys(Instant.now().plusSeconds(5))).containsExactly(key);
        } finally {
            lostFound.toFile().setReadable(true);
            lostFound.toFile().setExecutable(true);
        }
    }

    @Test
    void rejectsKeysThatCouldTraverseDirectories() throws Exception {
        LocalFileStorageService storage = new LocalFileStorageService(new UploadProperties(dir.toString(), 10, 10, 7, 5));
        assertThatThrownBy(() -> storage.read("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete("..\\secret")).isInstanceOf(IllegalArgumentException.class);
    }
}
