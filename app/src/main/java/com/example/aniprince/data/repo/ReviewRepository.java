package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Review;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Product reviews, kept at products/{productId}/reviews/{buyerUid}. A buyer may review a product once
 * it was in one of their completed orders (the rules check the order). Queries use no filters, so no
 * index is needed; sorting is done on the phone.
 */
public class ReviewRepository {

    public static final int MAX_COMMENT = 300;

    private final FirebaseFirestore db;

    public ReviewRepository() {
        this(FirebaseFirestore.getInstance());
    }

    public ReviewRepository(FirebaseFirestore db) {
        this.db = db;
    }

    /** Average and count over all reviews, plus the list, newest first. */
    public record Summary(double average, int count, List<Review> reviews) {
    }

    public Task<Summary> list(String productId) {
        return Fs.background(() -> {
            List<Review> list = Fs.await(db.collection(Fs.PRODUCTS).document(productId)
                    .collection(Fs.REVIEWS).limit(500).get()).toObjects(Review.class);
            list.sort((a, b) -> Objects.compare(b.getUpdatedAt(), a.getUpdatedAt(),
                    Comparator.nullsLast(Comparator.naturalOrder())));
            double sum = 0;
            for (Review r : list) {
                sum += r.getRating();
            }
            return new Summary(list.isEmpty() ? 0 : sum / list.size(), list.size(), list);
        });
    }

    /**
     * What this buyer can do for the product: the completed order that lets them review it (null when
     * none), and their review so far (null when none).
     */
    public record Mine(String orderId, Review review) {
        public boolean canReview() {
            return orderId != null;
        }
    }

    public Task<Mine> mine(AuthUser user, String productId) {
        return Fs.background(() -> {
            if (user == null || user.role() == null || !user.role().isBuyer()) {
                return new Mine(null, null);
            }
            String orderId = null;
            for (Order o : Fs.await(db.collection(Fs.ORDERS).whereEqualTo("buyerId", user.uid()).get())
                    .toObjects(Order.class)) {
                if (o.getStatus() == OrderStatus.COMPLETED && o.getProductIds() != null
                        && o.getProductIds().contains(productId)) {
                    orderId = o.getId();
                    break;
                }
            }
            DocumentSnapshot d = Fs.await(ref(productId, user.uid()).get());
            Review review = d.exists() ? d.toObject(Review.class) : null;
            if (review != null && review.getOrderId() != null) {
                orderId = orderId == null ? review.getOrderId() : orderId;
            }
            return new Mine(orderId, review);
        });
    }

    /** The buyer's own review of the product, or null. */
    public Task<Review> myReview(AuthUser user, String productId) {
        return Fs.background(() -> {
            DocumentSnapshot d = Fs.await(ref(productId, user.requireBuyer().uid()).get());
            return d.exists() ? d.toObject(Review.class) : null;
        });
    }

    /** Saves the buyer's review, replacing their earlier one for this product. */
    public Task<Void> save(AuthUser user, String productId, String orderId, String buyerName, int rating,
                           String comment) {
        return Fs.background(() -> {
            AuthUser buyer = user.requireBuyer();
            if (rating < 1 || rating > 5) {
                throw AppException.invalid("Choose 1 to 5 stars");
            }
            if (orderId == null) {
                throw AppException.forbidden("You can review a product after an order with it is completed");
            }
            String text = Fs.clean(comment, MAX_COMMENT);
            String name = Fs.clean(buyerName == null || buyerName.isBlank() ? "Customer" : buyerName.trim(), 200);
            if (name.length() > 80) {
                name = name.substring(0, 80);
            }
            DocumentReference ref = ref(productId, buyer.uid());
            boolean exists = Fs.await(ref.get()).exists();
            Map<String, Object> data = new HashMap<>();
            data.put("buyerId", buyer.uid());
            data.put("buyerName", name);
            data.put("rating", (long) rating);
            data.put("comment", text);
            data.put("orderId", orderId);
            data.put("updatedAt", FieldValue.serverTimestamp());
            if (exists) {
                Fs.await(ref.update(data));
            } else {
                data.put("createdAt", FieldValue.serverTimestamp());
                Fs.await(ref.set(data));
            }
            return null;
        });
    }

    public Task<Void> delete(AuthUser user, String productId) {
        return ref(productId, user.requireBuyer().uid()).delete();
    }

    private DocumentReference ref(String productId, String uid) {
        return db.collection(Fs.PRODUCTS).document(productId).collection(Fs.REVIEWS).document(uid);
    }
}
