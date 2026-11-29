package com.aistudyguide.services.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * OpenRouter configuration. Every value has a default, so the application starts with an empty key or model
 * (PROJECT.md §17.3). Never log {@code apiKey} or return it from the API.
 *
 * @param providerDataCollection sent as {@code provider.data_collection} to OpenRouter: {@code deny} (default)
 *                               only routes to providers that do not store or train on data.
 */
@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        String apiKey,
        String model,
        String baseUrl,
        int requestTimeoutSeconds,
        int maxOutputTokens,
        int maxRequestsPerUserPerDay,
        String providerDataCollection) {

    public LlmProperties {
        baseUrl = StringUtils.hasText(baseUrl) ? baseUrl.replaceAll("/+$", "") : "https://openrouter.ai/api/v1";
        providerDataCollection = StringUtils.hasText(providerDataCollection) ? providerDataCollection : "deny";
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && StringUtils.hasText(model);
    }

    @Override
    public String toString() {
        return "LlmProperties[model=" + model + ", baseUrl=" + baseUrl + ", apiKey=" + (StringUtils.hasText(apiKey) ? "***" : "") + "]";
    }
}
