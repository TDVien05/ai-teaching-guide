package com.aistudyguide.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.upload")
public record UploadProperties(String dir, int maxFileMb, int maxPdfPages) {
}
