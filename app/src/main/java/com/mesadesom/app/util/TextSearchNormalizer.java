package com.mesadesom.app.util;

import java.text.Normalizer;
import java.util.Locale;

public final class TextSearchNormalizer {
    private TextSearchNormalizer() {
    }

    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        String stripped = decomposed.replaceAll("\\p{M}+", "");
        return stripped.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    public static boolean matches(String query, String... fields) {
        String normalizedQuery = normalize(query);
        if (normalizedQuery.isEmpty()) {
            return true;
        }
        if (fields == null || fields.length == 0) {
            return false;
        }
        for (String field : fields) {
            if (normalize(field).contains(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }
}
