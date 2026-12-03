package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Firestore has no full-text search, so each product stores the prefixes of the words in its name.
 * A search for "kang" then becomes {@code whereArrayContains("searchKeywords", "kang")}.
 */
public final class KeywordIndexer {

    private static final int MAX_PREFIX = 15;
    private static final int MAX_KEYWORDS = 80;

    private KeywordIndexer() {
    }

    public static List<String> keywords(String productName, Category category) {
        Set<String> out = new LinkedHashSet<>();
        for (String token : normalize(productName).split(" ")) {
            for (int i = 1; i <= Math.min(token.length(), MAX_PREFIX); i++) {
                out.add(token.substring(0, i));
            }
        }
        for (String token : normalize(category.label()).split(" ")) {
            if (!token.isEmpty()) {
                out.add(token);
            }
        }
        out.remove("");
        List<String> list = new ArrayList<>(out);
        return list.size() > MAX_KEYWORDS ? List.copyOf(list.subList(0, MAX_KEYWORDS)) : list;
    }

    /** The token to look up for a search box query, or null when the query has no letters or digits. */
    public static String searchToken(String query) {
        if (query == null) {
            return null;
        }
        String norm = normalize(query);
        if (norm.isEmpty()) {
            return null;
        }
        String first = norm.split(" ")[0];
        return first.length() > MAX_PREFIX ? first.substring(0, MAX_PREFIX) : first;
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
