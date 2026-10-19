package com.aistudyguide.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param retentionDays         số ngày giữ file gốc (ảnh/PDF) trước khi tự xoá; nội dung đã trích xuất vẫn giữ theo bài tập
 * @param maxFilesPerAssignment số tệp tối đa cho một bài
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
