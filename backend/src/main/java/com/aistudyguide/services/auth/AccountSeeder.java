package com.aistudyguide.services.auth;

import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StringUtils;

/**
 * Creates a configured staff account if it does not exist yet. An existing account is never changed: its password is
 * not reset and its role is not changed. Credentials are never logged.
 */
abstract class AccountSeeder implements ApplicationRunner {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_.]{3,32}");
    static final int MIN_PASSWORD_CHARS = 6;

    private final Logger log = LoggerFactory.getLogger(getClass());
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final User.Role role;
    private final String configuredUsername;
    private final String password;

    AccountSeeder(UserRepository users, PasswordEncoder passwordEncoder, User.Role role, String username,
                  String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.role = role;
        this.configuredUsername = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = configuredUsername == null ? "" : configuredUsername.trim();
        if (username.isEmpty() && !StringUtils.hasText(password)) {
            return;
        }
        if (!USERNAME.matcher(username).matches() || !StringUtils.hasText(password)
                || password.length() < MIN_PASSWORD_CHARS || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.warn("{} seed skipped: set a valid username and a password of {} to 72 characters",
                    role, MIN_PASSWORD_CHARS);
            return;
        }
        Optional<User> existing = users.findByUsernameIgnoreCase(username);
        if (existing.isPresent()) {
            if (existing.get().getRole() != role) {
                log.warn("{} seed skipped: the configured username belongs to an account with another role", role);
            }
            return;
        }
        users.save(create(username, passwordEncoder.encode(password)));
        log.info("{} account created from the seed configuration", role);
    }

    abstract User create(String username, String passwordHash);
}
