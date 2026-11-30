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
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Creates the configured admin account if it does not exist yet. An existing account is never changed: its password is
 * not reset and a student account with the same username is not promoted. Credentials are never logged.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_.]{3,32}");
    static final int MIN_PASSWORD_CHARS = 12;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AdminSeedProperties properties;

    public AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder, AdminSeedProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = properties.username() == null ? "" : properties.username().trim();
        String password = properties.password();
        if (username.isEmpty() && !StringUtils.hasText(password)) {
            return;
        }
        if (!USERNAME.matcher(username).matches() || !StringUtils.hasText(password)
                || password.length() < MIN_PASSWORD_CHARS || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.warn("Admin seed skipped: set a valid username and a password of {} to 72 characters",
                    MIN_PASSWORD_CHARS);
            return;
        }
        Optional<User> existing = users.findByUsernameIgnoreCase(username);
        if (existing.isPresent()) {
            if (existing.get().getRole() != User.Role.ADMIN) {
                log.warn("Admin seed skipped: the configured username belongs to a non-admin account");
            }
            return;
        }
        users.save(User.admin(username, "Quản trị viên", passwordEncoder.encode(password)));
        log.info("Admin account created from the seed configuration");
    }
}
