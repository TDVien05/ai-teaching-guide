package com.aistudyguide.services.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Credentials of the admin account to create at startup. Read from ENV only; blank means no account is created. */
@ConfigurationProperties(prefix = "app.admin-seed")
public record AdminSeedProperties(String username, String password) {

    @Override
    public String toString() {
        return "AdminSeedProperties[hidden]";
    }
}
