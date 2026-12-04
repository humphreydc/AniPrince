package com.example.aniprince.data.domain;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Browse sorting runs in the Firestore query, so every filter and sort mix needs a composite index. */
public class BrowseSortTest {

    @Test
    public void sortsMapToQueryFields() {
        assertEquals("nameLower", BrowseSort.NAME.field());
        assertFalse(BrowseSort.NAME.descending());
        assertEquals("priceCentavos", BrowseSort.PRICE_LOW.field());
        assertFalse(BrowseSort.PRICE_LOW.descending());
        assertEquals("priceCentavos", BrowseSort.PRICE_HIGH.field());
        assertTrue(BrowseSort.PRICE_HIGH.descending());
        assertEquals("createdAt", BrowseSort.NEWEST.field());
        assertTrue(BrowseSort.NEWEST.descending());
        assertSame(BrowseSort.NAME, BrowseSort.orDefault(null));
        assertSame(BrowseSort.NEWEST, BrowseSort.orDefault(BrowseSort.NEWEST));
    }

    @Test
    public void pageSizeIsBounded() {
        assertEquals(20, BrowseSort.pageSize(0));
        assertEquals(20, BrowseSort.pageSize(-3));
        assertEquals(5, BrowseSort.pageSize(5));
        assertEquals(50, BrowseSort.pageSize(500));
    }

    @Test
    public void everyBrowseQueryHasAnIndex() throws IOException {
        String indexes = readIndexes().replaceAll("\\s", "");
        List<String> missing = new ArrayList<>();
        for (int mask = 0; mask < 16; mask++) {
            boolean search = (mask & 1) != 0;
            boolean category = (mask & 2) != 0;
            boolean unit = (mask & 4) != 0;
            boolean inStock = (mask & 8) != 0;
            for (BrowseSort sort : BrowseSort.values()) {
                StringBuilder fields = new StringBuilder("\"collectionGroup\":\"products\",\"queryScope\":\"COLLECTION\",\"fields\":[");
                if (search) {
                    fields.append("{\"fieldPath\":\"searchKeywords\",\"arrayConfig\":\"CONTAINS\"},");
                }
                fields.append(asc("status"));
                if (category) {
                    fields.append(asc("category"));
                }
                if (unit) {
                    fields.append(asc("unit"));
                }
                if (inStock) {
                    fields.append(asc("inStock"));
                }
                fields.append("{\"fieldPath\":\"").append(sort.field()).append("\",\"order\":\"")
                        .append(sort.descending() ? "DESCENDING" : "ASCENDING").append("\"}]");
                if (!indexes.contains(fields)) {
                    missing.add("search=" + search + " category=" + category + " unit=" + unit
                            + " inStock=" + inStock + " sort=" + sort);
                }
            }
        }
        assertTrue("Missing products indexes in firestore.indexes.json: " + missing, missing.isEmpty());
    }

    private static String asc(String field) {
        return "{\"fieldPath\":\"" + field + "\",\"order\":\"ASCENDING\"},";
    }

    private static String readIndexes() throws IOException {
        for (String candidate : new String[]{"../firebase/firestore.indexes.json", "firebase/firestore.indexes.json"}) {
            Path path = Paths.get(candidate);
            if (Files.exists(path)) {
                return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("firebase/firestore.indexes.json not found from " + Paths.get("").toAbsolutePath());
    }
}
