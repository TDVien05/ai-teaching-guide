package com.aistudyguide.services.attachment;

import java.util.Optional;

/**
 * Detects file types by magic bytes; does NOT trust the client's Content-Type or file extension (PROJECT.md §13).
 * Allowlist: PDF, JPEG, PNG, WEBP.
 */
public final class FileTypeSniffer {

    public enum Kind { PDF, IMAGE }

    public record DetectedType(String mediaType, Kind kind) {
    }

    private FileTypeSniffer() {
    }

    public static Optional<DetectedType> detect(byte[] b) {
        if (b == null || b.length < 12) {
            return Optional.empty();
        }
        if (startsWith(b, 0, (byte) '%', (byte) 'P', (byte) 'D', (byte) 'F', (byte) '-')) {
            return Optional.of(new DetectedType("application/pdf", Kind.PDF));
        }
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(new DetectedType("image/jpeg", Kind.IMAGE));
        }
        if (startsWith(b, 0, (byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G', (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A)) {
            return Optional.of(new DetectedType("image/png", Kind.IMAGE));
        }
        if (startsWith(b, 0, (byte) 'R', (byte) 'I', (byte) 'F', (byte) 'F')
                && startsWith(b, 8, (byte) 'W', (byte) 'E', (byte) 'B', (byte) 'P')) {
            return Optional.of(new DetectedType("image/webp", Kind.IMAGE));
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, int offset, byte... prefix) {
        if (data.length < offset + prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
