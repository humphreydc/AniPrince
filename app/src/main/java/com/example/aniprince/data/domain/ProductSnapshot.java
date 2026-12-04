package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Unit;

/** The parts of a product the checkout rules need, read inside the order transaction. */
public record ProductSnapshot(
        String id,
        String farmerId,
        String farmerName,
        String farmName,
        String name,
        String packContents,
        Category category,
        Unit unit,
        long priceCentavos,
        Long bulkPriceCentavos,
        Long bulkMinHundredths,
        long minOrderHundredths,
        StockLevel stock,
        boolean active) {

    public static ProductSnapshot of(Product p) {
        return new ProductSnapshot(p.getId(), p.getFarmerId(), p.getFarmerName(), p.getFarmName(), p.getName(), p.getPackContents(),
                p.getCategory(), p.getUnit(), p.getPriceCentavos(), p.getBulkPriceCentavos(), p.getBulkMinHundredths(),
                p.getMinOrderHundredths(), new StockLevel(p.getAvailableHundredths(), p.getReservedHundredths()),
                p.getStatus() == ProductStatus.ACTIVE);
    }
}
