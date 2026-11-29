package com.aistudyguide.services.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param retentionDays         days to keep original files (image/PDF) before automatic deletion; extracted content is kept with the assignment
 * @param maxFilesPerAssignment maximum number of files per assignment
 */
@ConfigurationProperties(prefix = "app.upload")
public record UploadProperties(String dir, int maxFileMb, int maxPdfPages, int retentionDays, int maxFilesPerAssignment) {

    public UploadProperties {
        retentionDays = retentionDays <= 0 ? 7 : retentionDays;
        maxFilesPerAssignment = maxFilesPerAssignment <= 0 ? 5 : maxFilesPerAssignment;
        maxPdfPages = maxPdfPages <= 0 ? 10 : maxPdfPages;
        maxFileMb = maxFileMb <= 0 ? 10 : maxFileMb;
    }

    public long maxFileBytes() {
        return maxFileMb * 1024L * 1024L;
    }
}
