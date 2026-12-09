package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Unit;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Browse filters, sorts and pages on the phone, so Firestore needs no composite index for it. */
public class BrowseSortTest {

    private static Product product(String id, String name, long price, long createdSeconds, Category category,
                                   Unit unit, boolean inStock) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        p.setNameLower(name.toLowerCase());
        p.setPriceCentavos(price);
        p.setCreatedAt(new Timestamp(createdSeconds, 0));
        p.setCategory(category);
        p.setUnit(unit);
        p.setInStock(inStock);
        p.setSearchKeywords(Arrays.asList(name.toLowerCase().substring(0, 3)));
        return p;
    }

    private static List<Product> catalog() {
        List<Product> list = new ArrayList<>();
        list.add(product("a", "Tomato", 8000, 100, Category.VEGETABLES, Unit.KILOGRAM, true));
        list.add(product("b", "Mango", 12000, 300, Category.FRUITS, Unit.KILOGRAM, true));
        list.add(product("c", "Rice", 5000, 200, Category.GRAINS, Unit.KILOGRAM, false));
        list.add(product("d", "Pechay", 3000, 500, Category.VEGETABLES, Unit.BUNDLE, true));
        list.add(product("e", "Banana", 8000, 400, Category.FRUITS, Unit.KILOGRAM, true));
        list.add(product("f", "Carrot", 9000, 600, Category.VEGETABLES, Unit.KILOGRAM, true));
        list.add(product("g", "Ampalaya", 7000, 50, Category.VEGETABLES, Unit.KILOGRAM, true));
        return list;
    }

    private static List<String> ids(List<Product> list) {
        List<String> out = new ArrayList<>();
        for (Product p : list) out.add(p.getId());
        return out;
    }

    /** Walks every page the way Load more does. */
    private static List<String> allPages(BrowseSort sort, int pageSize) {
        List<String> seen = new ArrayList<>();
        String after = null;
        for (int guard = 0; guard < 20; guard++) {
            List<Product> page = BrowseSort.page(catalog(), null, null, false, null, sort, after, pageSize);
            seen.addAll(ids(page));
            if (page.size() < pageSize) break;
            after = page.get(page.size() - 1).getId();
        }
        return seen;
    }

    @Test
    public void sortsTheWholeCatalogAcrossPages() {
        assertEquals(Arrays.asList("g", "e", "f", "b", "d", "c", "a"), allPages(BrowseSort.NAME, 3));
        // Tomato and Banana tie at 8000; the id keeps them in a fixed order.
        assertEquals(Arrays.asList("d", "c", "g", "a", "e", "f", "b"), allPages(BrowseSort.PRICE_LOW, 3));
        assertEquals(Arrays.asList("b", "f", "a", "e", "g", "c", "d"), allPages(BrowseSort.PRICE_HIGH, 3));
        assertEquals(Arrays.asList("f", "d", "e", "b", "c", "a", "g"), allPages(BrowseSort.NEWEST, 3));
    }

    @Test
    public void loadMoreNeverRepeats() {
        for (BrowseSort sort : BrowseSort.values()) {
            List<String> seen = allPages(sort, 2);
            Set<String> unique = new HashSet<>(seen);
            assertEquals(sort + " repeated products: " + seen, seen.size(), unique.size());
            assertEquals(7, seen.size());
        }
    }

    @Test
    public void filtersBeforePaging() {
        assertEquals(Arrays.asList("g", "f", "a"), ids(BrowseSort.page(catalog(), Category.VEGETABLES, Unit.KILOGRAM,
                true, null, BrowseSort.NAME, null, 20)));
        assertEquals(Arrays.asList("a"), ids(BrowseSort.page(catalog(), null, null, false, "tom",
                BrowseSort.NAME, null, 20)));
        assertTrue(BrowseSort.page(catalog(), null, null, true, "ric", BrowseSort.NAME, null, 20).isEmpty());
        assertTrue(BrowseSort.page(catalog(), null, null, false, null, BrowseSort.NAME, "gone", 20).isEmpty());
    }

    @Test
    public void filterReturnsEveryMatchSortedWithNoPageCap() {
        List<Product> many = new java.util.ArrayList<>();
        for (int i = 0; i < 120; i++) {
            many.addAll(catalog());
        }
        // Browse shows the whole filtered list a screenful at a time, so filter() must not stop at a page.
        assertEquals(120 * catalog().size(), BrowseSort.filter(many, null, null, false, null, BrowseSort.NAME).size());
        assertEquals(ids(BrowseSort.page(catalog(), Category.VEGETABLES, Unit.KILOGRAM, true, null, BrowseSort.NAME, null, 20)),
                ids(BrowseSort.filter(catalog(), Category.VEGETABLES, Unit.KILOGRAM, true, null, BrowseSort.NAME)));
    }

    @Test
    public void defaultsAndPageSize() {
        assertSame(BrowseSort.NAME, BrowseSort.orDefault(null));
        assertEquals(20, BrowseSort.pageSize(0));
        assertEquals(5, BrowseSort.pageSize(5));
        assertEquals(50, BrowseSort.pageSize(500));
    }
}
