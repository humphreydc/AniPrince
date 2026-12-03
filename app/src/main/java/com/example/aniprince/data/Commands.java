package com.example.aniprince.data;

import com.example.aniprince.data.model.BusinessType;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Unit;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * What the screens pass to the repositories. They carry no prices or totals:
 * money is always computed from the product documents, and firestore.rules re-checks it.
 * Quantities a person types are BigDecimal (e.g. 2.5); the repositories turn them into hundredths.
 */
public final class Commands {

    private Commands() {
    }

    public record Checkout(FulfillmentMethod fulfillment, String addressId, PaymentMethod paymentMethod,
                           String note, List<String> productIds) {
    }

    public record Reason(String reason) {
    }

    public record PaymentReference(String reference) {
    }

    public record CartQuantity(BigDecimal quantity) {
    }

    public record NewProduct(String name, String description, Category category, Unit unit, BigDecimal price,
                             BigDecimal bulkPrice, BigDecimal bulkMinQty, BigDecimal minOrderQty,
                             Date harvestDate, BigDecimal initialQuantity, List<String> photoUrls) {
    }

    /** Category and unit are fixed once a product exists; archive it and create a new one instead. */
    public record ProductUpdate(String name, String description, BigDecimal price, BigDecimal bulkPrice,
                                BigDecimal bulkMinQty, BigDecimal minOrderQty, List<String> photoUrls) {
    }

    public record Harvest(Date harvestDate, BigDecimal quantity, String note) {
    }

    public record StockAdjustment(MovementType type, BigDecimal quantity, String reason) {
    }

    public record FarmDetails(String farmName, String barangay, String municipality, String province,
                              String rsbsaNumber, Double farmSizeHectares, List<Category> producedCategories,
                              boolean producerAttestation) {
    }

    public record BusinessDetails(String businessName, BusinessType businessType, String registrationNumber,
                                  String contactPerson) {
    }

    public record Registration(Role role, String fullName, String phone, FarmDetails farm,
                               BusinessDetails business) {
    }

    public record ProfileUpdate(String fullName, String phone, String photoUrl, FarmDetails farm,
                                BusinessDetails business) {
    }

    public record NewAddress(String label, String recipientName, String phone, String street, String barangay,
                             String municipality, String province, String postalCode, String notes) {
    }

    public record BrowseFilter(Category category, Unit unit, boolean inStockOnly, String search, String after,
                               int limit) {
    }

    public record PlacedOrder(String orderId, String orderNo, String farmName, long totalCentavos) {
    }

    public record CheckoutResult(String checkoutId, List<PlacedOrder> orders, long grandTotalCentavos,
                                 List<String> failures) {
    }
}
