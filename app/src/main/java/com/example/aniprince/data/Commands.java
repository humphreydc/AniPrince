package com.example.aniprince.data;

import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.model.BusinessType;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.PaymentMethod;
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

    /** "I can deliver 50 kg tomatoes on Friday." */
    public record HarvestNoticeDraft(String productName, Category category, Unit unit, BigDecimal quantity,
                                     Date availableDate, String note) {
    }

    public record FarmDetails(String farmName, String barangay, String municipality, String province,
                              String rsbsaNumber, Double farmSizeHectares, List<Category> producedCategories,
                              boolean producerAttestation) {
    }

    public record BusinessDetails(String businessName, BusinessType businessType, String registrationNumber,
                                  String contactPerson) {
    }

    /**
     * Sign-up from the app. It always makes a customer: farmer (and business buyer) accounts are
     * created by the co-op with the role already set, never from the app.
     */
    public record Registration(String fullName, String phone) {
    }

    /**
     * What a person may change on their own profile (firestore.rules allow only these). Null leaves a
     * value as it is. Farm details, payout details and the role are managed by the association.
     */
    /**
     * Changes to one's own profile. For every field null means "leave as is"; for photoUrl,
     * birthDate, gender and bio an empty string clears it.
     */
    public record ProfileUpdate(String fullName, String phone, String photoUrl, Boolean isBusiness,
                                String businessName, String birthDate, String gender, String bio) {

        public static ProfileUpdate photo(String url) {
            return new ProfileUpdate(null, null, url, null, null, null, null, null);
        }
    }

    /** Gender choices on the profile (stored as shown). */
    public static final java.util.List<String> GENDERS =
            java.util.List.of("Female", "Male", "Non-binary", "Prefer not to say");

    public record NewAddress(String label, String recipientName, String phone, String street, String barangay,
                             String municipality, String province, String postalCode, String notes) {
    }

    /**
     * {@code after} is the id of the last product on the previous page (null for the first page).
     * A null {@code sort} means name order.
     */
    public record BrowseFilter(Category category, Unit unit, boolean inStockOnly, String search, BrowseSort sort,
                               String after, int limit) {
    }

    /** The order a checkout created (one per checkout). */
    public record PlacedOrder(String orderId, String orderNo, String orderReceiptNo, long totalCentavos,
                              PaymentMethod paymentMethod) {
    }
}
