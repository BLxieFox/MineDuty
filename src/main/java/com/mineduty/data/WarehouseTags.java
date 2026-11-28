package com.mineduty.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class WarehouseTags {
    public static final String DEFAULT_TAG = "通用";
    public static final int MAX_LENGTH = 32;
    public static final int MAX_TAGS = 16;

    private WarehouseTags() {
    }

    public static String normalize(String tag) {
        String normalized = tag == null ? "" : tag.trim();
        if (normalized.isEmpty()) {
            return DEFAULT_TAG;
        }
        return normalized.length() <= MAX_LENGTH
                ? normalized : normalized.substring(0, MAX_LENGTH);
    }

    public static List<String> parse(String text) {
        if (text == null || text.isBlank()) {
            return List.of(DEFAULT_TAG);
        }
        Set<String> result = new LinkedHashSet<>();
        for (String part : text.split("[,，;；\\n]+")) {
            if (!part.isBlank() && result.size() < MAX_TAGS) {
                result.add(normalize(part));
            }
        }
        if (result.isEmpty()) {
            result.add(DEFAULT_TAG);
        }
        return List.copyOf(result);
    }

    public static List<String> unique(Collection<String> tags) {
        Set<String> result = new LinkedHashSet<>();
        for (String tag : tags) {
            result.add(normalize(tag));
            if (result.size() >= MAX_TAGS) {
                break;
            }
        }
        return List.copyOf(result);
    }

    public static boolean allows(Collection<String> allowedTags, String tag) {
        String target = normalize(tag).toLowerCase(Locale.ROOT);
        for (String allowed : allowedTags) {
            if (normalize(allowed).toLowerCase(Locale.ROOT).equals(target)) {
                return true;
            }
        }
        return false;
    }

    public static String display(List<String> tags) {
        return String.join(" · ", new ArrayList<>(tags));
    }
}
