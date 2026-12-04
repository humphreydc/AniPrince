package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.CartItem;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cart for customers and business buyers. Quantities are checked against stock here (and by the
 * rules) so buyers find out early; the binding check happens inside the checkout transaction.
 */
public class CartRepository {

    private final FirebaseFirestore db;

    public CartRepository() {
        this(FirebaseFirestore.getInstance());
    }

    public CartRepository(FirebaseFirestore db) {
        this.db = db;
    }

    public Task<List<CartItem>> list(AuthUser user) {
        return Fs.background(() -> Fs.await(items(user.requireBuyer().uid())
                .orderBy("addedAt", Query.Direction.ASCENDING).get()).toObjects(CartItem.class));
    }

    /** Adds the product or replaces its quantity, in whole units (e.g. 3 packs). */
    public Task<CartItem> put(AuthUser user, String productId, BigDecimal quantity) {
        return Fs.background(() -> {
            AuthUser buyer = user.requireBuyer();
            Product p = Fs.await(db.collection(Fs.PRODUCTS).document(productId).get()).toObject(Product.class);
            if (p == null) {
                throw AppException.notFound("Product");
            }
            if (p.getStatus() != ProductStatus.ACTIVE) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, p.getName() + " is no longer for sale");
            }
            if (buyer.uid().equals(p.getFarmerId())) {
                throw AppException.forbidden("You cannot buy your own product");
            }
            long qty = Qty.require(quantity, p.getUnit(), "Quantity");
            if (qty < p.getMinOrderHundredths()) {
                throw new AppException(ErrorCode.INVALID_QUANTITY, "The minimum order is "
                        + Qty.format(p.getMinOrderHundredths()) + " " + p.getUnit().symbol());
            }
            if (qty > p.getAvailableHundredths()) {
                throw new AppException(ErrorCode.INSUFFICIENT_STOCK, "Only "
                        + Qty.format(p.getAvailableHundredths()) + " " + p.getUnit().symbol() + " available");
            }
            DocumentReference ref = items(buyer.uid()).document(productId);
            CartItem existing = Fs.await(ref.get()).toObject(CartItem.class);
            if (existing == null && Fs.await(items(buyer.uid()).get()).size() >= AppRules.MAX_LINES_PER_ORDER) {
                throw AppException.invalid("One order can have up to " + AppRules.MAX_LINES_PER_ORDER
                        + " different products. Check out your cart first, then order the rest.");
            }
            CartItem item = new CartItem();
            item.setId(productId);
            item.setProductId(productId);
            item.setFarmerId(p.getFarmerId());
            item.setQuantityHundredths(qty);
            item.setAddedAt(existing == null ? null : existing.getAddedAt());
            Fs.await(ref.set(item));
            return item;
        });
    }

    public Task<Void> remove(AuthUser user, String productId) {
        return Fs.background(() -> {
            Fs.await(items(user.requireBuyer().uid()).document(productId).delete());
            return null;
        });
    }

    private CollectionReference items(String uid) {
        return db.collection(Fs.CARTS).document(uid).collection(Fs.CART_ITEMS);
    }
}
