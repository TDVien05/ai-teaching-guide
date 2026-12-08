package com.aistudyguide.services.auth;

import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the configured teacher account (see {@link AccountSeeder}). */
@Component
public class TeacherSeeder extends AccountSeeder {

    public TeacherSeeder(UserRepository users, PasswordEncoder passwordEncoder, TeacherSeedProperties properties) {
        super(users, passwordEncoder, User.Role.TEACHER, properties.username(), properties.password());
    }

    @Override
    User create(String username, String passwordHash) {
        return User.teacher(username, "Giảng viên", passwordHash);
    }
}
