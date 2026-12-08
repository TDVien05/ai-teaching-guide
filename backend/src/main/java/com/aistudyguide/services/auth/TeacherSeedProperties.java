package com.aistudyguide.services.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Credentials of the teacher account to create at startup. Read from ENV only; blank means no account is created. */
@ConfigurationProperties(prefix = "app.teacher-seed")
public record TeacherSeedProperties(String username, String password) {

    @Override
    public String toString() {
        return "TeacherSeedProperties[hidden]";
    }
}
