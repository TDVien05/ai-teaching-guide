package com.aistudyguide.services.auth;

import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the configured admin account (see {@link AccountSeeder}). */
@Component
public class AdminSeeder extends AccountSeeder {

    public AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder, AdminSeedProperties properties) {
        super(users, passwordEncoder, User.Role.ADMIN, properties.username(), properties.password());
    }

    @Override
    User create(String username, String passwordHash) {
        return User.admin(username, "Quản trị viên", passwordHash);
    }
}
