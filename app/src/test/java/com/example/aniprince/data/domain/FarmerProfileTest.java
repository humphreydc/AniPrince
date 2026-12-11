package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;

import org.junit.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** A farmer's profile page: their details and every product they list, from the active products. */
public class FarmerProfileTest {

    private static Product product(String id, String name, String farmerId, String farmerName, Category c,
                                   boolean inStock) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        p.setNameLower(name.toLowerCase());
        p.setFarmerId(farmerId);
        p.setFarmerName(farmerName);
        p.setFarmName("Bukid ni Ana");
        p.setFarmMunicipality("Lipa");
        p.setFarmProvince("Batangas");
        p.setCategory(c);
        p.setInStock(inStock);
        return p;
    }

    private static List<Product> catalog() {
        List<Product> list = new ArrayList<>();
        list.add(product("a", "Tomato", "f1", "Ana Reyes", Category.VEGETABLES, true));
        list.add(product("b", "Mango", "f1", "Ana Reyes", Category.FRUITS, true));
        list.add(product("c", "Ampalaya", "f1", "Ana Reyes", Category.VEGETABLES, false));
        list.add(product("d", "Pechay", "f2", "Pedro", Category.VEGETABLES, true));
        list.add(product("e", "Okra", "f3", null, Category.VEGETABLES, false));
        return list;
    }

    @Test
    public void listsEveryProductInStockFirst() {
        FarmerProfile f = FarmerProfile.of(catalog(), "f1");
        assertEquals("Ana Reyes", f.displayName());
        assertEquals("Bukid ni Ana", f.farmLine());
        assertEquals("Lipa, Batangas", f.town);
        assertEquals(2, f.onSale);
        assertEquals(EnumSet.of(Category.VEGETABLES, Category.FRUITS), f.categories);
        List<String> ids = new ArrayList<>();
        for (Product p : f.products) ids.add(p.getId());
        assertEquals(List.of("b", "a", "c"), ids); // Mango, Tomato, then sold-out Ampalaya
    }

    @Test
    public void fallsBackToFarmNameAndHandlesUnknownFarmers() {
        FarmerProfile f = FarmerProfile.of(catalog(), "f3");
        assertEquals("Bukid ni Ana", f.displayName());
        assertNull(f.farmLine());
        assertEquals(0, f.onSale);
        assertNull(FarmerProfile.of(catalog(), "nobody"));
        assertNull(FarmerProfile.of(catalog(), null));
    }

    @Test
    public void townHandlesMissingParts() {
        Product p = new Product();
        assertEquals("", FarmerProfile.town(p));
        p.setFarmProvince("Quezon");
        assertEquals("Quezon", FarmerProfile.town(p));
    }
}
