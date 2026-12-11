package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** Browse's farmer filter: one farmer's listing, worked out on the phone from active products. */
public class BrowseFarmersTest {

    private static Product product(String id, String name, String farmerId, String farmerName, boolean inStock) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        p.setNameLower(name.toLowerCase());
        p.setFarmerId(farmerId);
        p.setFarmerName(farmerName);
        p.setFarmName(farmerName == null ? "Bukid ni X" : farmerName + " Farm");
        p.setFarmMunicipality("Lipa");
        p.setFarmProvince("Batangas");
        p.setCategory(Category.VEGETABLES);
        p.setInStock(inStock);
        return p;
    }

    private static List<Product> catalog() {
        List<Product> list = new ArrayList<>();
        list.add(product("a", "Tomato", "f2", "pedro", true));
        list.add(product("b", "Mango", "f1", "Ana", true));
        list.add(product("c", "Rice", "f1", "Ana", false));
        list.add(product("d", "Pechay", "f2", "pedro", true));
        list.add(product("e", "Okra", "f3", "Zeny", false));
        list.add(product("f", "Gabi", null, "Nobody", true));
        list.add(product("g", "Ampalaya", "f4", null, true));
        return list;
    }

    @Test
    public void listsFarmersWithInStockProductsSortedByName() {
        List<BrowseFarmers.Farmer> farmers = BrowseFarmers.list(catalog());
        assertEquals(3, farmers.size());
        assertEquals("Ana", farmers.get(0).displayName());
        assertEquals(1, farmers.get(0).productCount);
        assertEquals("Bukid ni X", farmers.get(1).displayName()); // no farmer name: farm name
        assertEquals("pedro", farmers.get(2).displayName());       // case ignored when sorting
        assertEquals(2, farmers.get(2).productCount);
        assertEquals("Lipa, Batangas", farmers.get(2).town);
        assertNull(BrowseFarmers.find(farmers, "f3")); // nothing in stock
    }

    @Test
    public void filterKeepsOneFarmersProducts() {
        List<Product> mine = BrowseSort.filter(catalog(), "f2", null, null, true, null, BrowseSort.NAME);
        assertEquals(2, mine.size());
        assertEquals("d", mine.get(0).getId());
        assertEquals("a", mine.get(1).getId());
        assertEquals(7, BrowseSort.filter(catalog(), null, null, null, false, null, BrowseSort.NAME).size());
    }

    @Test
    public void townHandlesMissingParts() {
        Product p = new Product();
        assertEquals("", BrowseFarmers.town(p));
        p.setFarmProvince("Quezon");
        assertEquals("Quezon", BrowseFarmers.town(p));
    }
}
