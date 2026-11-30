package com.aistudyguide.services.library;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Upload limits for admin documents, separate from the student limits. */
@ConfigurationProperties(prefix = "app.library")
public record LibraryProperties(int maxFileMb, int maxPdfPages) {

    /** The servlet multipart limits in application.yml and the Nginx admin location are sized for this value. */
    private static final int FILE_MB_CEILING = 50;

    public LibraryProperties {
        maxFileMb = maxFileMb <= 0 ? FILE_MB_CEILING : Math.min(maxFileMb, FILE_MB_CEILING);
        maxPdfPages = maxPdfPages <= 0 ? 300 : maxPdfPages;
    }

    public long maxFileBytes() {
        return maxFileMb * 1024L * 1024L;
    }
}
