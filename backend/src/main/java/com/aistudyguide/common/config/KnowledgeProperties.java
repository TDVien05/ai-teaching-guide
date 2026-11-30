package com.aistudyguide.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Knowledge graph settings. Without a Neo4j address and password the application still starts and documents are only
 * stored.
 *
 * @param maxPages the most pages one document may send to the AI; each page is a paid call
 */
@ConfigurationProperties(prefix = "app.knowledge")
public record KnowledgeProperties(String neo4jUri, String neo4jUsername, String neo4jPassword, int maxPages) {

    public KnowledgeProperties {
        neo4jUsername = StringUtils.hasText(neo4jUsername) ? neo4jUsername : "neo4j";
        maxPages = maxPages <= 0 ? 150 : maxPages;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(neo4jUri) && StringUtils.hasText(neo4jPassword);
    }

    @Override
    public String toString() {
        return "KnowledgeProperties[neo4jUri=" + neo4jUri + ", maxPages=" + maxPages + "]";
    }
}
