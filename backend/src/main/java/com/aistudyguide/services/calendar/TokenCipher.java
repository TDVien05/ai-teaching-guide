package com.aistudyguide.services.calendar;

import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

/** AES-256-GCM (a random IV per value) with a key derived from the configured secret. */
class TokenCipher {

    // shortcut: a fixed salt, since the secret is one value for the whole app; use a per-install salt if keys are ever shared.
    private static final String SALT = "6169737475647967";

    private final TextEncryptor encryptor;

    TokenCipher(String secret) {
        this.encryptor = Encryptors.delux(secret, SALT);
    }

    String encrypt(String plain) {
        return encryptor.encrypt(plain);
    }

    String decrypt(String stored) {
        return encryptor.decrypt(stored);
    }
}
