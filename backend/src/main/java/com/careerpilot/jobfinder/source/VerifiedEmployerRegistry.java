package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Maintainable registry of HTTP-verified ATS employer boards loaded from
 * {@code classpath:jobfinder/verified-employers.json}. Keeps employer additions
 * declarative and prevents unverified slug-guessing collisions.
 */
@Component
public class VerifiedEmployerRegistry {

    private static final Logger log = LoggerFactory.getLogger(VerifiedEmployerRegistry.class);
    private static final String REGISTRY_PATH = "jobfinder/verified-employers.json";

    public record EmployerEntry(
            String ats,
            String token,
            String employerName,
            String sector,
            boolean indiaVerified,
            boolean enabled
    ) {}

    private final List<EmployerEntry> entries;
    private final Map<String, EmployerEntry> byAtsAndToken;

    public VerifiedEmployerRegistry(ObjectMapper objectMapper) {
        List<EmployerEntry> loaded = loadEntries(objectMapper);
        this.entries = List.copyOf(loaded);
        Map<String, EmployerEntry> index = new LinkedHashMap<>();
        for (EmployerEntry entry : loaded) {
            if (entry.ats() != null && entry.token() != null) {
                index.put(key(entry.ats(), entry.token()), entry);
            }
        }
        this.byAtsAndToken = Map.copyOf(index);
    }

    public List<EmployerEntry> getAllEntries() {
        return entries;
    }

    public List<String> resolveTokens(String atsType, List<String> explicitConfigured, JobFinderProperties properties) {
        Set<String> tokens = new LinkedHashSet<>();
        if (explicitConfigured != null) {
            for (String t : explicitConfigured) {
                if (t != null && !t.isBlank()) {
                    tokens.add(t.trim());
                }
            }
        }
        if (properties != null && properties.isVerifiedRegistryEnabled()) {
            for (EmployerEntry entry : entries) {
                if (entry.enabled() && atsType.equalsIgnoreCase(entry.ats()) && entry.token() != null && !entry.token().isBlank()) {
                    tokens.add(entry.token().trim());
                }
            }
        }
        return new ArrayList<>(tokens);
    }

    public String resolveEmployerName(String atsType, String token, String fallbackName) {
        if (atsType != null && token != null) {
            EmployerEntry entry = byAtsAndToken.get(key(atsType, token));
            if (entry != null && entry.employerName() != null && !entry.employerName().isBlank()) {
                return entry.employerName();
            }
        }
        return fallbackName;
    }

    private static String key(String ats, String token) {
        return ats.trim().toUpperCase(Locale.ROOT) + "::" + token.trim().toLowerCase(Locale.ROOT);
    }

    private List<EmployerEntry> loadEntries(ObjectMapper objectMapper) {
        try {
            ClassPathResource resource = new ClassPathResource(REGISTRY_PATH);
            if (!resource.exists()) {
                log.warn("Verified employer registry resource not found at {}", REGISTRY_PATH);
                return List.of();
            }
            try (InputStream is = resource.getInputStream()) {
                return objectMapper.readValue(is, new TypeReference<>() {});
            }
        } catch (Exception ex) {
            log.warn("Could not load verified employer registry cleanly: {}", ex.getMessage());
            return List.of();
        }
    }
}
