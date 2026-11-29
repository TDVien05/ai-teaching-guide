package com.aistudyguide.services.llm;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Loads versioned prompts from {@code classpath:prompts/<id>.txt}. Lines starting with "# " are metadata
 * (e.g. {@code # version: 2026-10-19.1}) and are not sent to the model.
 */
@Component
public class PromptTemplates {

    public record Prompt(String id, String version, String text) {
    }

    private final Map<String, Prompt> cache = new ConcurrentHashMap<>();

    public Prompt get(String id) {
        return cache.computeIfAbsent(id, PromptTemplates::load);
    }

    private static Prompt load(String id) {
        ClassPathResource resource = new ClassPathResource("prompts/" + id + ".txt");
        try (InputStream in = resource.getInputStream()) {
            String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            String version = raw.lines()
                    .filter(l -> l.startsWith("# version:"))
                    .map(l -> l.substring("# version:".length()).trim())
                    .findFirst().orElse("unversioned");
            String text = raw.lines().filter(l -> !l.startsWith("# ")).collect(Collectors.joining("\n")).strip();
            return new Prompt(id, version, text);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing prompt " + id, e);
        }
    }
}
